package app.adcheck.catalog.application;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import app.adcheck.ad.domain.Genre;
import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.PhotoFiles;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.FactClashes;
import app.adcheck.catalog.domain.Product;
import app.adcheck.catalog.domain.ProductPhotos;
import app.adcheck.shared.domain.ProductLine;
import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.NotFoundException;
import app.adcheck.shared.domain.number.KoreanNumbers;

/** 제품 등록·수정·숨기기와 상세 조회를 맡는다. */

public class ManageProducts {

	private final ProductStore products;
	private final BrandStore brands;
	private final PhotoFiles uploads;
	public ManageProducts(ProductStore products, BrandStore brands, PhotoFiles uploads) {
		this.products = products;
		this.brands = brands;
		this.uploads = uploads;
	}

	public record ProductInput(
			String name,
			String price,
			String salesUrl,
			/** 이 제품의 타깃. 보내지 않으면 그대로, 빈 값이면 브랜드 타깃을 쓴다 */
			String target) {
	}

	public record ImportInput(boolean ownPhotos, List<String> urls) {}
	public record CandidateInput(boolean ownPhotos) {}

	/** @param source 어디서 온 사실인지 (판매 페이지·사진 후보를 저장할 때). 없으면 직접 입력 */
	public record FactInput(String content, String evidence, BrandFact.Source source) {
		public FactInput(String content, String evidence) {
			this(content, evidence, null);
		}
	}

	public record KindInput(Asset.Kind kind) {
	}

	/** 제품 사진 순서 전체 (맨 앞이 대표) */
	public record OrderInput(List<UUID> photoIds) {
	}

	public record PhotoView(UUID id, Asset.Kind kind, String originalName, String url, PhotoFocus focus, Asset.AnalysisStatus analysisStatus) {
		public PhotoView(UUID id, Asset.Kind kind, String originalName, String url, PhotoFocus focus) {
			this(id, kind, originalName, url, focus, null);
		}
		public PhotoView(UUID id, Asset.Kind kind, String originalName, String url) {
			this(id, kind, originalName, url, null);
		}
	}

	/** 목록용 요약. 새 광고 화면의 제품 고르기에 쓴다. factCount는 글에 쓸 수 있는 확정 사실 수다 */
	public record ProductSummary(UUID id, String name, String price, String salesUrl, int photoCount, int factCount,
			String thumbnailUrl, String genre) {
	}

	/**
	 * @param facts      사실 전부 (확정·확정 대기·이전 값)
	 * @param photoLimit 제품당 사진 수 한도 (화면이 '3/15장'처럼 보여 주고, 다 차면 올리기를 막는다)
	 */
	public record ProductDetail(Product product, List<BrandFact> facts, List<PhotoView> photos, int photoLimit) {
		public FactClashes.FactReview factReview() {
			return new FactClashes(new KoreanNumbers(), product.name()).review(facts);
		}

		/** 상세페이지 구성을 처음 고를 업종: 제품의 마지막 광고 장르로 정한다 (장르→업종은 Genre 한 곳에서) */
		public ProductLine detailCategory() {
			return Genre.stored(product.genre()).productLine();
		}
	}

	public List<ProductSummary> list(UserId user, UUID brandId) {
		brands.find(user, brandId).orElseThrow(() -> new NotFoundException("브랜드"));
		return products.list(user, brandId).stream().map(p -> {
			var photos = brands.productPhotos(user, p.id());
			String thumb = ProductPhotos.cover(photos).map(this::url).orElse(null);
			return new ProductSummary(p.id(), p.name(), p.price(), p.salesUrl(), photos.size(),
					(int) products.facts(user, p.id()).stream().filter(BrandFact::confirmed).count(), thumb, p.genre());
		}).toList();
	}

	public ProductDetail create(UserId user, UUID brandId, ProductInput input) {
		brands.find(user, brandId).orElseThrow(() -> new NotFoundException("브랜드"));
		UUID id = products.insert(user, brandId, input.name().strip(), blankToNull(input.price()),
				blankToNull(input.salesUrl()));
		return detail(user, id);
	}

	public ProductDetail get(UserId user, UUID id) {
		return detail(user, id);
	}

	public ProductDetail update(UserId user, UUID id, ProductInput input) {
		if (!products.update(user, id, input.name().strip(), blankToNull(input.price()), blankToNull(input.salesUrl()),
				input.target() == null ? null : input.target().strip())) {
			throw new NotFoundException("제품");
		}
		return detail(user, id);
	}

	/** 제품 삭제: 목록에서만 숨긴다 (지난 광고·게시 기록은 현황판에 남는다) */

	public void delete(UserId user, UUID id) {
		if (!products.hide(user, id)) throw new NotFoundException("제품");
	}

	/** 상세 정보 줄 목록을 통째로 바꾼다. 줄 수·길이·빈 값 검사는 ProductSpecs가 한다. */
	public ProductDetail setSpecs(UserId user, UUID id, ProductSpecs specs) {
		if (!products.setSpecs(user, id, specs)) throw new NotFoundException("제품");
		return detail(user, id);
	}

	private ProductDetail detail(UserId user, UUID id) {
		Product p = require(user, id);
		return new ProductDetail(p, products.facts(user, id),
				brands.productPhotos(user, id).stream().map(this::view).toList(), ProductPhotos.MAX);
	}

	private Product require(UserId user, UUID id) {
		return products.find(user, id).orElseThrow(() -> new NotFoundException("제품"));
	}

	private PhotoView view(Asset a) {
		return new PhotoView(a.id(), a.kind(), a.originalName(), url(a), a.focus(), a.analysisStatus());
	}

	private String url(Asset a) {
		return uploads.url(a.storagePath(), Duration.ofHours(1));
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}
}
