package app.adcheck.catalog.application;

import java.net.URI;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.ImageInspector;
import app.adcheck.catalog.application.port.PhotoFiles;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.application.port.SalesPageReader;
import app.adcheck.catalog.domain.Product;
import app.adcheck.catalog.domain.PhotoRules;
import app.adcheck.catalog.domain.ProductPhotos;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.NotFoundException;

/**
 * 판매 링크에서 제품 사진 가져오기. 후보를 보여주고, 사용자가 고른 것만 제품 사진으로 저장한다.
 * 남의 사진을 가져다 쓰는 것을 막기 위해 호출하는 쪽에서 "내 상품 사진" 확인을 받는다.
 */
public class PhotoImporter {

	/** 한 번에 가져올 수 있는 사진 수 */
	public static final int MAX_IMPORT = 8;

	public record Candidate(String url, int width, int height) {
	}

	public record Candidates(List<Candidate> candidates, String note) {
	}

	private final ProductStore products;
	private final BrandStore brands;
	private final PhotoFiles uploads;
	private final SalesPageReader salesPage;
	private final ImageInspector images;
	private final PhotoKindFinder kinds;

	public PhotoImporter(ProductStore products, BrandStore brands, PhotoFiles uploads, SalesPageReader salesPage, ImageInspector images,
			PhotoKindFinder kinds) {
		this.kinds = kinds;
		this.products = products;
		this.brands = brands;
		this.uploads = uploads;
		this.salesPage = salesPage;
		this.images = images;
	}

	public Candidates candidates(UserId user, UUID productId) {
		Product p = products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
		if (p.salesUrl() == null || p.salesUrl().isBlank()) {
			return new Candidates(List.of(), "제품에 판매 링크가 없어요. 링크를 넣거나 사진을 직접 올려주세요");
		}
		List<String> urls;
		try {
			urls = salesPage.imageUrls(p.salesUrl());
		} catch (SalesPageReader.FetchFailed e) {
			return new Candidates(List.of(), "판매 페이지: " + e.getMessage());
		}
		if (urls.isEmpty()) return new Candidates(List.of(), "판매 페이지에서 사진을 찾지 못했어요. 직접 올려주세요");

		// 크기를 확인하려고 후보를 내려받는다 (동시에, 한 장씩 실패해도 계속)
		var seen = new HashSet<String>();
		List<Candidate> out = new ArrayList<>();
		try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
			var jobs = urls.stream().map(u -> CompletableFuture.supplyAsync(() -> probe(u), pool)).toList();
			for (var j : jobs) {
				Probed pr = j.join();
				if (pr != null && seen.add(pr.hash())) out.add(new Candidate(pr.url(), pr.width(), pr.height()));
			}
		}
		String note = out.isEmpty() ? "쓸 수 있는 크기의 사진을 찾지 못했어요. 상세 설명이 이미지로만 되어 있을 수 있어요. 직접 올려주세요" : null;
		return new Candidates(out, note);
	}

	private record Probed(String url, int width, int height, String hash) {
	}

	private Probed probe(String url) {
		try {
			var img = salesPage.image(url);
			var size = images.size(img.body(), img.contentType());
			if (size != null && (Math.min(size.width(), size.height()) < PhotoRules.MIN_SIDE || Math.max(size.width(), size.height()) > 3L * Math.min(size.width(), size.height()))) {
				return null;
			}
			// WebP는 크기를 읽지 못한다. 파일이 아주 작으면 아이콘으로 본다
			if (size == null && img.body().length < 20_000) return null;
			return new Probed(url, size == null ? 0 : size.width(), size == null ? 0 : size.height(), sha(img.body()));
		} catch (SalesPageReader.FetchFailed e) {
			return null;
		}
	}

	/** 사용자가 고른 사진을 내려받아 제품 사진으로 저장한다. 실패한 것은 건너뛰고 이유를 돌려준다. */
	public record Imported(List<UUID> assetIds, List<String> failures) {
	}

	public Imported importPhotos(UserId user, UUID productId, List<String> urls) {
		Product p = products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
		if (urls == null || urls.isEmpty()) throw new BadRequestException("가져올 사진을 골라주세요");
		if (urls.size() > MAX_IMPORT) throw new BadRequestException("한 번에 " + MAX_IMPORT + "장까지 가져올 수 있어요");
		ProductPhotos.requireRoom(brands.productPhotos(user, productId).size(), new HashSet<>(urls).size());
		List<UUID> ids = new ArrayList<>();
		List<String> failures = new ArrayList<>();
		Set<String> done = new HashSet<>();
		for (String url : urls) {
			if (!done.add(url)) continue;
			try {
				var img = salesPage.image(url);
				var size = images.size(img.body(), img.contentType());
				if (size != null && Math.min(size.width(), size.height()) < PhotoRules.MIN_SIDE) {
					failures.add("너무 작은 사진이에요");
					continue;
				}
				var existing = brands.productPhotos(user, productId);
				var kind = kinds.analyze(user, productId, img.body(), img.contentType(), existing);
				var stored = uploads.store(user, "products/" + productId + "/photos", img.body(), img.contentType());
				ids.add(brands.addAsset(user, p.brandId(), productId, kind.kind(), stored.path(), stored.contentType(), fileName(img.finalUri()), kind.focus()));
			} catch (SalesPageReader.FetchFailed e) {
				failures.add(e.getMessage());
			}
		}
		return new Imported(ids, failures);
	}

	private static String sha(byte[] b) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String fileName(URI uri) {
		String path = uri.getPath() == null ? "" : uri.getPath();
		String name = path.substring(path.lastIndexOf('/') + 1);
		return name.isBlank() ? "판매 페이지 사진" : name.length() > 80 ? name.substring(0, 80) : name;
	}
}
