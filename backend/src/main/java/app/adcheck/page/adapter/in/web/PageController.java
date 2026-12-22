package app.adcheck.page.adapter.in.web;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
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

import app.adcheck.page.adapter.in.web.PageViews.PageBlock;
import app.adcheck.page.adapter.in.web.PageViews.PageCategoryView;
import app.adcheck.page.adapter.in.web.PageViews.PageCreated;
import app.adcheck.page.adapter.in.web.PageViews.PageDropped;
import app.adcheck.page.adapter.in.web.PageViews.PageExported;
import app.adcheck.page.adapter.in.web.PageViews.PageFact;
import app.adcheck.page.adapter.in.web.PageViews.PageFinding;
import app.adcheck.page.adapter.in.web.PageViews.PagePhoto;
import app.adcheck.page.adapter.in.web.PageViews.PageReportView;
import app.adcheck.page.adapter.in.web.PageViews.PageSection;
import app.adcheck.page.adapter.in.web.PageViews.PageSummary;
import app.adcheck.page.adapter.in.web.PageViews.PageView;
import app.adcheck.page.application.EditPage;
import app.adcheck.page.application.PageQueries;
import app.adcheck.page.application.PageRequests;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageCategory;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.platform.storage.SignedUrls;
import app.adcheck.shared.domain.UserId;

/** 블로그 글·상세페이지 API. 남의 글·제품은 404다. */
@RestController
public class PageController {

	/** 화면에 보여 줄 이미지 주소의 수명 (카드 이미지와 같다) */
	private static final Duration VIEW_TTL = Duration.ofHours(1);
	/** 내보낸 HTML에 넣는 사진 주소의 수명. 쇼핑몰에 붙여 두고 쓰므로 길게 잡는다 */
	private static final Duration EXPORT_TTL = Duration.ofDays(365);

	private final PageRequests requests;
	private final PageQueries queries;
	private final EditPage editor;
	private final SignedUrls signedUrls;

	public PageController(PageRequests requests, PageQueries queries, EditPage editor, SignedUrls signedUrls) {
		this.requests = requests;
		this.queries = queries;
		this.editor = editor;
		this.signedUrls = signedUrls;
	}

	/**
	 * @param includePrice 가격을 글에 넣을지 (비우면 넣는다)
	 * @param mustInclude  꼭 넣을 내용 (선택)
	 * @param tone         말투 메모 (선택)
	 * @param factCodes    글에 쓸 사실 번호 (선택). 비우면 확정된 사실 전부. 확정이 아닌 번호가 있으면 400
	 * @param notices      글 끝에 붙일 필수 고지 (선택). AI가 쓰지 않고 서버가 NOTICE 블록으로 붙인다
	 * @param category     상세페이지의 업종별 구성 (선택). 비우면 제품의 마지막 광고 장르로 정한다 (의류·화장품·식품, 그 밖은 일반). 블로그는 무시한다
	 */
	public record CreatePage(@NotNull PageKind kind, Boolean includePrice, @Size(max = 500) String mustInclude,
			@Size(max = 200) String tone, @Size(max = 100) List<@Size(max = 40) String> factCodes,
			@Size(max = 10) List<@Size(max = 200) String> notices, PageCategory category) {
	}

	/**
	 * @param text   고친 글 (지울 때는 비운다)
	 * @param remove true면 블록을 지운다
	 */
	public record EditBlock(@NotNull @Min(0) Integer sectionIndex, @NotNull @Min(0) Integer blockIndex,
			@Size(max = 2000) String text, Boolean remove) {
	}

	/** @param order 새 순서. i번째 값은 새 i번째 자리에 놓을 지금 구역의 순번 (모든 구역을 한 번씩) */
	public record SectionOrder(@NotNull @Size(max = 50) List<@NotNull @Min(0) Integer> order) {
	}

	/** @param photoId 이 제품의 사진. 비우면 그 구역의 사진을 뺀다 */
	public record SectionPhoto(UUID photoId) {
	}

	@PostMapping("/api/products/{productId}/pages")
	@ResponseStatus(HttpStatus.ACCEPTED)
	PageCreated create(UserId user, @PathVariable UUID productId, @Valid @RequestBody CreatePage body) {
		var options = new PageOptions(body.includePrice() == null || body.includePrice(), body.mustInclude(), body.tone(),
				body.factCodes(), body.notices(), body.category());
		return new PageCreated(requests.create(user, productId, body.kind(), options));
	}

	/** 상세페이지의 업종별 구성 목록 (만들기 화면의 선택지). 이름·설명은 서버 한 곳에서 정한다 */
	@GetMapping("/api/pages/categories")
	List<PageCategoryView> categories() {
		return Arrays.stream(PageCategory.values()).map(c -> new PageCategoryView(c, c.label(), c.hint())).toList();
	}

	@GetMapping("/api/products/{productId}/pages")
	List<PageSummary> list(UserId user, @PathVariable UUID productId) {
		return queries.list(user, productId).stream()
				.map(p -> new PageSummary(p.id(), p.kind(), p.status(), p.title(), p.exportable(), p.createdAt())).toList();
	}

	@GetMapping("/api/pages/{id}")
	PageView get(UserId user, @PathVariable UUID id) {
		return view(queries.get(user, id));
	}

	/** 블록 하나를 고치거나 지운다. 규칙 검수를 다시 돌린 결과를 돌려준다 (상세페이지는 이미지도 다시 그린다) */
	@PatchMapping("/api/pages/{id}/blocks")
	PageView edit(UserId user, @PathVariable UUID id, @Valid @RequestBody EditBlock body) {
		Page edited = editor.edit(user, id, body.sectionIndex(), body.blockIndex(), body.text(), Boolean.TRUE.equals(body.remove()));
		return view(queries.detail(user, edited));
	}

	/** 구역 순서를 바꾼다. 규칙 검수를 다시 돌린 결과를 돌려준다 (상세페이지는 이미지도 다시 그린다) */
	@PutMapping("/api/pages/{id}/sections/order")
	PageView reorderSections(UserId user, @PathVariable UUID id, @Valid @RequestBody SectionOrder body) {
		return view(queries.detail(user, editor.reorder(user, id, body.order())));
	}

	/** 구역 하나를 지운다. 필수 고지가 든 구역과 하나뿐인 구역은 400 */
	@DeleteMapping("/api/pages/{id}/sections/{index}")
	PageView removeSection(UserId user, @PathVariable UUID id, @PathVariable int index) {
		return view(queries.detail(user, editor.removeSection(user, id, index)));
	}

	/** 구역의 사진을 바꾸거나 뺀다. 이 제품의 사진이 아니면 400 */
	@PutMapping("/api/pages/{id}/sections/{index}/photo")
	PageView changeSectionPhoto(UserId user, @PathVariable UUID id, @PathVariable int index, @RequestBody SectionPhoto body) {
		return view(queries.detail(user, editor.changePhoto(user, id, index, body.photoId())));
	}

	@PostMapping("/api/pages/{id}/sections/{index}/stock-photo")
	PageView anotherStockPhoto(UserId user, @PathVariable UUID id, @PathVariable int index) {
		return view(queries.detail(user, editor.anotherStockPhoto(user, id, index)));
	}

	/** 글은 그대로 두고 지금 사실로 규칙 검수를 다시 한다 (원본을 바로잡은 뒤). 다 만들어지지 않은 글은 409. AI·크레딧을 쓰지 않는다 */
	@PostMapping("/api/pages/{id}/check")
	PageView recheck(UserId user, @PathVariable UUID id) {
		return view(queries.detail(user, editor.recheck(user, id)));
	}

	/** 실패한 글을 다시 만든다 */
	@PostMapping("/api/pages/{id}/retry")
	@ResponseStatus(HttpStatus.ACCEPTED)
	PageCreated retry(UserId user, @PathVariable UUID id) {
		return new PageCreated(requests.retry(user, id));
	}

	/** @param format md 또는 html. 검수를 통과하지 못한 글은 409 */
	@GetMapping("/api/pages/{id}/export")
	PageExported export(UserId user, @PathVariable UUID id, @RequestParam(defaultValue = "md") String format) {
		var exported = queries.export(user, id, format, path -> signedUrls.publicUrl(path, EXPORT_TTL));
		return new PageExported(exported.format(), exported.content());
	}

	@DeleteMapping("/api/pages/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(UserId user, @PathVariable UUID id) {
		requests.delete(user, id);
	}

	private PageView view(PageQueries.Detail detail) {
		Page page = detail.page();
		var sections = page.draft().sections().stream().map(s -> {
			String path = s.photoId() == null ? null : detail.photoPaths().get(s.photoId());
			return new PageSection(s.kind(), page.options().layout().sectionLabel(s.kind()), s.heading(),
					path == null ? null : signedUrls.url(path, VIEW_TTL), path == null ? null : s.photoId(), s.stockPhoto(),
					s.blocks().stream().map(b -> new PageBlock(b.type(), b.text(), b.factIds())).toList());
		}).toList();
		var findings = page.report().findings().stream().map(f -> new PageFinding(f.rule(), f.severity(), f.sectionIndex(),
				f.blockIndex(), f.found(), f.suggest(), f.message())).toList();
		return new PageView(page.id(), page.productId(), page.kind(), page.locale(), page.status(),
				page.stage() == null ? null : page.stage().label(), page.title(), sections,
				new PageReportView(page.report().passed(), findings),
				page.dropped().stream().map(d -> new PageDropped(d.text(), d.reason())).toList(),
				detail.facts().stream().map(f -> new PageFact(f.code(), f.content(), f.evidence())).toList(),
				page.images().stream().map(path -> signedUrls.url(path, VIEW_TTL)).toList(), page.error(),
				detail.photoPaths().entrySet().stream()
						.map(e -> new PagePhoto(e.getKey(), signedUrls.url(e.getValue(), VIEW_TTL))).toList(),
				page.kind().rendered() ? page.options().layout() : null,
				page.kind().rendered() ? page.options().layout().label() : null);
	}
}
