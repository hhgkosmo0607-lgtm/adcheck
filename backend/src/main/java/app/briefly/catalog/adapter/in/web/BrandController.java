package app.briefly.catalog.adapter.in.web;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import app.briefly.catalog.adapter.in.web.ProductController.PhotoView;
import app.briefly.catalog.application.DeleteBrand;
import app.briefly.catalog.application.ManageBrands;
import app.briefly.catalog.application.ManageProducts;
import app.briefly.catalog.domain.Brand;
import app.briefly.shared.domain.UserId;

/**
 * 브랜드 설정. 처음에는 이름만 받고(나머지는 기본값), 말투·색·로고·금지 표현은 필요할 때 채운다.
 * 제품·사진·장점은 ProductController (새 광고 화면에서 올린다).
 */
@RestController
@RequestMapping("/api/brands")
public class BrandController {

	private final ManageBrands useCases;
	private final DeleteBrand deletion;

	public BrandController(ManageBrands useCases, DeleteBrand deletion) {
		this.useCases = useCases;
		this.deletion = deletion;
	}

	public record BrandInput(
			@NotBlank @Size(max = 60) String name,
			@Size(max = 200) String target,
			Brand.Tone tone,
			Brand.Category category,
			List<@Size(max = 40) String> forbiddenTerms,
			Brand.Design design,
			/** 필수 고지 (선택). 보내지 않으면 수정할 때 저장된 값을 그대로 둔다. 빈 목록이면 모두 지운다 */
			@Size(max = 10) List<@Size(max = 100) String> requiredNotices) {

		ManageBrands.BrandInput toInput() {
			return new ManageBrands.BrandInput(name, target, tone, category, forbiddenTerms, design, requiredNotices);
		}
	}

	public record BrandDetail(Brand brand, String logoUrl) {
	}

	/** 목록 한 줄. 브랜드 칸은 그대로 두고 로고 주소만 더해, 목록을 읽던 화면이 그대로 쓴다. */
	public record BrandListItem(UUID id, String name, String target, Brand.Tone tone, Brand.Category category,
			List<String> forbiddenTerms, Brand.Design design, String logoUrl, List<String> requiredNotices) {
		static BrandListItem of(ManageBrands.BrandDetail d) {
			Brand b = d.brand();
			return new BrandListItem(b.id(), b.name(), b.target(), b.tone(), b.category(), b.forbiddenTerms(), b.design(), d.logoUrl(),
					b.requiredNotices());
		}
	}

	@GetMapping
	List<BrandListItem> list(UserId user) {
		return useCases.list(user).stream().map(BrandListItem::of).toList();
	}
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	Brand create(UserId user, @Valid @RequestBody BrandInput input) {
		return useCases.create(user, input.toInput());
	}
	@GetMapping("/{id}")
	BrandDetail get(UserId user, @PathVariable UUID id) {
		var result = useCases.get(user, id);
		return view(result);
	}
	/** 로고는 따로 올리므로, 수정할 때 보낸 디자인에 로고가 없으면 기존 로고를 유지한다. */
	@PutMapping("/{id}")
	Brand update(UserId user, @PathVariable UUID id, @Valid @RequestBody BrandInput input) {
		return useCases.update(user, id, input.toInput());
	}
	@PostMapping(path = "/{id}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	BrandDetail uploadLogo(UserId user, @PathVariable UUID id, @RequestParam MultipartFile file) {
		var result = useCases.uploadLogo(user, id, Uploads.read(file));
		return view(result);
	}
	/** 제품에 묶이지 않는 주제 정보글의 참고 사진. */
	@PostMapping(path = "/{id}/topic-photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	PhotoView uploadTopicPhoto(UserId user, @PathVariable UUID id, @RequestParam MultipartFile file) {
		var result = useCases.uploadTopicPhoto(user, id, Uploads.read(file));
		return view(result);
	}
	/** 브랜드와 그 아래 제품·사진·광고·인스타 연결·파일을 모두 지운다. 인스타 게시물은 그대로 둔다 */
	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteBrand(UserId user, @PathVariable UUID id) {
		deletion.delete(user, id);
	}

	@DeleteMapping("/{id}/logo")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteLogo(UserId user, @PathVariable UUID id) {
		useCases.deleteLogo(user, id);
	}

	private static BrandDetail view(ManageBrands.BrandDetail result) {
		return new BrandDetail(result.brand(), result.logoUrl());
	}
	private static PhotoView view(ManageProducts.PhotoView result) {
		return new PhotoView(result.id(), result.kind(), result.originalName(), result.url());
	}
}
