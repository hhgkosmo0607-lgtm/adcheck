package app.adcheck.catalog.application;

import java.time.Duration;
import java.util.UUID;

import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.ImageInspector;
import app.adcheck.catalog.application.port.PhotoFiles;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.catalog.domain.PhotoRules;
import app.adcheck.catalog.domain.Product;
import app.adcheck.catalog.domain.ProductPhotos;
import app.adcheck.shared.domain.PhotoPaths;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.NotFoundException;

/** 제품 사진 올리기·분류·가져오기·순서·삭제를 맡는다. */
public final class ManageProductPhotos {
	private final ProductStore products;
	private final BrandStore brands;
	private final PhotoFiles uploads;
	private final ImageInspector images;
	private final PhotoImporter importer;
	public ManageProductPhotos(ProductStore products, BrandStore brands, PhotoFiles uploads,
			PhotoImporter importer, ImageInspector images) {
		this.products = products;
		this.brands = brands;
		this.uploads = uploads;
		this.importer = importer;
		this.images = images;
	}

	// ---- 사진 ----

	/**
	 * 사진 올리기. 새 사진은 맨 뒤에 붙는다 (맨 앞 사진이 대표). 종류는 사용자가 고르지 않는다:
	 * 기본 종류로 먼저 저장하고 뒤에서 분석한다. kind를 보내면 사용자 종류로 저장하고 분석하지 않는다.
	 */

	public ManageProducts.PhotoView upload(UserId user, UUID id, Asset.Kind kind,
			PhotoFiles.Upload file) {
		Product p = require(user, id);
		PhotoRules.requireProductKind(kind);
		var existing = brands.productPhotos(user, id);
		ProductPhotos.requireRoom(existing.size(), 1);
		PhotoRules.extension(file.contentType());
		var size = images.size(file.bytes(), file.contentType());
		if (size != null) PhotoRules.requireSize(size.width(), size.height());
		var stored = uploads.store(user, "products/" + id + "/photos", file);
		UUID assetId;
		try {
			assetId = brands.addProductPhoto(user, p.brandId(), id, kind, stored.path(), stored.contentType(), file.originalName());
		} catch (RuntimeException e) {
			uploads.delete(stored.path());
			throw e;
		}
		return view(brands.asset(user, assetId).orElseThrow());
	}

	/** 판매 링크의 사진 후보. 저장하지 않고, 화면에서 고른 것만 /photo-import로 저장한다. */

	public PhotoImporter.Candidates photoCandidates(UserId user, UUID id, ManageProducts.CandidateInput input) {
		PhotoRules.requireOwn(input.ownPhotos());
		return importer.candidates(user, id);
	}

	public PhotoImporter.Imported importPhotos(UserId user, UUID id, ManageProducts.ImportInput input) {
		PhotoRules.requireOwn(input.ownPhotos());
		return importer.importPhotos(user, id, input.urls());
	}

	public ManageProducts.PhotoView setKind(UserId user, UUID id, UUID photoId, ManageProducts.KindInput input) {
		requirePhoto(user, id, photoId);
		PhotoRules.requireEditableKind(input.kind());
		brands.setAssetKind(user, photoId, input.kind());
		return view(brands.asset(user, photoId).orElseThrow());
	}

	/** 사진 순서 바꾸기: 그 제품의 사진 전부를 원하는 순서로 받는다. 맨 앞 사진이 광고의 표지가 된다 */
	public void reorderPhotos(UserId user, UUID id, ManageProducts.OrderInput input) {
		require(user, id);
		ProductPhotos.requireSameSet(brands.productPhotos(user, id), input.photoIds());
		brands.reorderPhotos(user, id, input.photoIds());
	}

	public void deletePhoto(UserId user, UUID id, UUID photoId) {
		Asset a = requirePhoto(user, id, photoId);
		brands.deleteAsset(user, photoId);
		uploads.delete(a.storagePath());
		try {
			// 누끼본은 카드를 그릴 때만 생겨 없을 수 있다. 없거나 못 지워도 사진 삭제는 성공
			uploads.delete(PhotoPaths.cutout(a.storagePath()));
		} catch (RuntimeException ignored) {
			// 남은 파일은 저장소 정리에서 지운다
		}
	}

	private Product require(UserId user, UUID id) {
		return products.find(user, id).orElseThrow(() -> new NotFoundException("제품"));
	}

	private Asset requirePhoto(UserId user, UUID productId, UUID photoId) {
		return brands.asset(user, photoId).filter(a -> productId.equals(a.productId()))
				.orElseThrow(() -> new NotFoundException("사진"));
	}

	private ManageProducts.PhotoView view(Asset a) {
		return new ManageProducts.PhotoView(a.id(), a.kind(), a.originalName(), url(a), a.focus(), a.analysisStatus());
	}

	private String url(Asset a) {
		return uploads.url(a.storagePath(), Duration.ofHours(1));
	}

}
