package app.adcheck.catalog.adapter.in.web;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import app.adcheck.catalog.application.FactFinder;
import app.adcheck.catalog.application.ReviewFinder;
import app.adcheck.catalog.application.SpecFinder;
import app.adcheck.catalog.application.ManageProducts;
import app.adcheck.catalog.application.ManageProductPhotos;
import app.adcheck.catalog.application.ManageProductFacts;
import app.adcheck.catalog.application.PhotoImporter;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.catalog.domain.BrandFact;
import app.adcheck.catalog.domain.FactClashes.FactReview;
import app.adcheck.catalog.domain.Product;
import app.adcheck.shared.domain.ProductLine;
import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.UserId;

/** 제품과 제품의 사진·장점. 새 광고 화면에서 바로 만들고 올린다. */
@RestController
public class ProductController {

	private final ManageProducts useCases;
	private final ManageProductPhotos photos;
	private final ManageProductFacts facts;

	private final ReviewFinder reviews;
	private final SpecFinder specs;
	public ProductController(ManageProducts useCases, ManageProductPhotos photos, ManageProductFacts facts, ReviewFinder reviews, SpecFinder specs) {
		this.useCases = useCases;
		this.photos = photos;
		this.facts = facts;
		this.reviews = reviews;
        this.specs = specs;
	}

    @PostMapping("/api/products/{id}/spec-suggestions")
    SpecFinder.SpecSuggestions suggestSpecs(UserId user, @PathVariable UUID id) {
        return specs.find(user, id);
    }

	@PostMapping("/api/products/{id}/review-suggestions")
	List<ReviewFinder.ReviewSuggestion> suggestReviews(UserId user, @PathVariable UUID id) {
		return reviews.find(user, id);
	}

	public record ProductInput(
			@NotBlank @Size(max = 80) String name,
			@Size(max = 40) String price,
			@Size(max = 500) String salesUrl,
			/** 이 제품의 타깃. 보내지 않으면 그대로, 빈 값이면 브랜드 타깃을 쓴다 */
			@Size(max = 200) String target) {
	}

	/** @param source 어디서 온 사실인지 (선택). 판매 페이지·사진 후보를 저장할 때 보낸다. 없으면 직접 입력 */
	public record FactInput(@NotBlank @Size(max = 200) String content, @Size(max = 200) String evidence, @Valid FactSource source) {
		ManageProducts.FactInput toInput() {
			return new ManageProducts.FactInput(content, evidence,
					source == null ? null : new BrandFact.Source(source.kind(), source.name(), source.locator(), source.quote()));
		}
	}

	/**
	 * 사실의 출처 (응답의 source와 같은 모양).
	 *
	 * @param kind MANUAL·PAGE·PHOTO. DOCUMENT는 문서를 올려서만 만들어진다 (보내면 400)
	 * @param name 판매 페이지 주소. PAGE인데 비우면 제품의 판매 링크를 넣는다
	 */
	public record FactSource(@NotNull BrandFact.SourceKind kind, @Size(max = 500) String name, @Size(max = 100) String locator,
			@Size(max = 500) String quote) {
	}

	/** 상세 정보 전체. 줄 수·길이·빈 값은 ProductSpecs가 검사한다 */
	public record SpecsInput(List<ProductSpecs.SpecLine> lines) {
	}

	public record KindInput(@NotNull Asset.Kind kind) {
	}

	/** 그 제품의 사진 전부를 원하는 순서로. 맨 앞 사진이 대표(표지)다 */
	public record PhotoOrderInput(@NotNull @Size(min = 1, max = 15) List<@NotNull UUID> photoIds) {
	}

	/** analysisStatus: PENDING이면 뒤에서 AI가 종류를 아직 보는 중 (화면에 "분석 중") */
	public record PhotoView(UUID id, Asset.Kind kind, String originalName, String url, PhotoFocus focus,
			Asset.AnalysisStatus analysisStatus) {
		public PhotoView(UUID id, Asset.Kind kind, String originalName, String url) {
			this(id, kind, originalName, url, null, null);
		}
	}

	/** 목록용 요약. 새 광고 화면의 제품 고르기에 쓴다. */
	public record ProductSummary(UUID id, String name, String price, String salesUrl, int photoCount, int factCount,
			String thumbnailUrl, String genre) {
	}

	/**
	 * @param photoLimit     제품당 사진 수 한도 (화면이 '3/15장'처럼 보여 주고, 다 차면 올리기를 막는다)
	 * @param detailCategory 상세페이지 구성 추천 (GENERAL·CLOTHING·COSMETICS·FOOD). 만들기 화면이 처음 고를 구성으로 쓴다
	 */
	public record ProductDetail(Product product, List<BrandFact> facts, List<PhotoView> photos, int photoLimit, ProductLine detailCategory,
			FactReview factReview) {
	}

	@GetMapping("/api/brands/{brandId}/products")
	List<ProductSummary> list(UserId user, @PathVariable UUID brandId) {
		return useCases.list(user, brandId).stream().map(ProductController::view).toList();
	}
	@PostMapping("/api/brands/{brandId}/products")
	@ResponseStatus(HttpStatus.CREATED)
	ProductDetail create(UserId user, @PathVariable UUID brandId, @Valid @RequestBody ProductInput input) {
		var result = useCases.create(user, brandId, new ManageProducts.ProductInput(input.name(), input.price(), input.salesUrl(), input.target()));
		return view(result);
	}
	@GetMapping("/api/products/{id}")
	ProductDetail get(UserId user, @PathVariable UUID id) {
		var result = useCases.get(user, id);
		return view(result);
	}
	@PutMapping("/api/products/{id}")
	ProductDetail update(UserId user, @PathVariable UUID id, @Valid @RequestBody ProductInput input) {
		var result = useCases.update(user, id, new ManageProducts.ProductInput(input.name(), input.price(), input.salesUrl(), input.target()));
		return view(result);
	}
	/** 상세 정보(항목·내용 줄, 최대 6줄)를 통째로 바꾼다. 빈 목록이면 지운다 */
	@PutMapping("/api/products/{id}/specs")
	ProductDetail setSpecs(UserId user, @PathVariable UUID id, @RequestBody SpecsInput input) {
		return view(useCases.setSpecs(user, id, new ProductSpecs(input.lines())));
	}
	/** 제품 삭제: 목록에서만 숨긴다 (지난 광고·게시 기록은 현황판에 남는다) */
	@DeleteMapping("/api/products/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(UserId user, @PathVariable UUID id) {
		useCases.delete(user, id);
	}
	// ---- 장점 ----

	/** 간편 모드: 판매 페이지·사진에서 장점 후보 찾기. 저장하지 않는다 (고른 것만 장점 추가로 저장). */
	@PostMapping("/api/products/{id}/fact-suggestions")
	FactFinder.Found suggestFacts(UserId user, @PathVariable UUID id) {
		return facts.suggestFacts(user, id);
	}
	@PostMapping("/api/products/{id}/facts")
	@ResponseStatus(HttpStatus.CREATED)
	BrandFact addFact(UserId user, @PathVariable UUID id, @Valid @RequestBody FactInput input) {
		return facts.addFact(user, id, input.toInput());
	}
	@PutMapping("/api/products/{id}/facts/{factId}")
	void updateFact(UserId user, @PathVariable UUID id, @PathVariable UUID factId, @Valid @RequestBody FactInput input) {
		facts.updateFact(user, id, factId, input.toInput());
	}
	@DeleteMapping("/api/products/{id}/facts/{factId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteFact(UserId user, @PathVariable UUID id, @PathVariable UUID factId) {
		facts.deleteFact(user, id, factId);
	}
	// ---- 사진 ----

	/**
	 * 사진 올리기. 새 사진은 맨 뒤에 붙는다 (맨 앞 사진이 대표). 종류는 보내지 않는다: AI가 사진을 보고 붙이고,
	 * 실패하면 기본 규칙으로. kind를 보내면 그대로 쓴다 (예전 화면·시험용).
	 */
	@PostMapping(path = "/api/products/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	PhotoView upload(UserId user, @PathVariable UUID id, @RequestParam(required = false) Asset.Kind kind,
			@RequestParam MultipartFile file) {
		var result = photos.upload(user, id, kind, Uploads.read(file));
		return view(result);
	}
	/** 가져오기 전에 "내 상품 사진"임을 확인받는다 (남의 쇼핑몰 사진을 가져다 쓰는 것을 막는다). */
	public record ImportInput(boolean ownPhotos, List<String> urls) {
	}

	public record CandidateInput(boolean ownPhotos) {
	}

	/** 판매 링크의 사진 후보. 저장하지 않고, 화면에서 고른 것만 /photo-import로 저장한다. */
	@PostMapping("/api/products/{id}/photo-candidates")
	PhotoImporter.Candidates photoCandidates(UserId user, @PathVariable UUID id, @RequestBody CandidateInput input) {
		return photos.photoCandidates(user, id, new ManageProducts.CandidateInput(input.ownPhotos()));
	}
	@PostMapping("/api/products/{id}/photo-import")
	PhotoImporter.Imported importPhotos(UserId user, @PathVariable UUID id, @RequestBody ImportInput input) {
		return photos.importPhotos(user, id, new ManageProducts.ImportInput(input.ownPhotos(), input.urls()));
	}

	/** 사진 순서 바꾸기 (끌어서 옮기기). 그 제품의 사진 전부를 보내야 하고, 빠지면 400, 남의 사진이면 404 */
	@PutMapping("/api/products/{id}/photos/order")
	ProductDetail reorderPhotos(UserId user, @PathVariable UUID id, @Valid @RequestBody PhotoOrderInput input) {
		photos.reorderPhotos(user, id, new ManageProducts.OrderInput(input.photoIds()));
		return view(useCases.get(user, id));
	}

	/** 사진 종류 바꾸기. 화면에서는 더 쓰지 않는다 (종류는 AI가 붙인다). 예전 앱 호환으로 남긴다 */
	@PatchMapping("/api/products/{id}/photos/{photoId}")
	PhotoView setKind(UserId user, @PathVariable UUID id, @PathVariable UUID photoId, @Valid @RequestBody KindInput input) {
		var result = photos.setKind(user, id, photoId, new ManageProducts.KindInput(input.kind()));
		return view(result);
	}
	@DeleteMapping("/api/products/{id}/photos/{photoId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deletePhoto(UserId user, @PathVariable UUID id, @PathVariable UUID photoId) {
		photos.deletePhoto(user, id, photoId);
	}

	private static PhotoView view(ManageProducts.PhotoView result) {
		return new PhotoView(result.id(), result.kind(), result.originalName(), result.url(), result.focus(),
				result.analysisStatus());
	}
	private static ProductDetail view(ManageProducts.ProductDetail result) {
		return new ProductDetail(result.product(), result.facts(), result.photos().stream().map(ProductController::view).toList(), result.photoLimit(),
				result.detailCategory(), result.factReview());
	}
	private static ProductSummary view(ManageProducts.ProductSummary result) {
		return new ProductSummary(result.id(), result.name(), result.price(), result.salesUrl(), result.photoCount(), result.factCount(), result.thumbnailUrl(), result.genre());
	}
}
