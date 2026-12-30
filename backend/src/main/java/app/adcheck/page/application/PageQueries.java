package app.adcheck.page.application;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.domain.Fact;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageExport;
import app.adcheck.page.domain.PageReport;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;

/** 글 조회·목록·내보내기. */
public class PageQueries {

	private final PageStore store;
	private final ProductSheets catalog;

	public PageQueries(PageStore store, ProductSheets catalog) {
		this.store = store;
		this.catalog = catalog;
	}

	/**
	 * 글 한 편과 화면이 풀어 보여 줄 재료.
	 *
	 * @param facts      근거 번호를 풀어 보여 줄 사실 목록
	 * @param photoPaths 제품 사진의 저장 경로 (사진 ID → 경로, 제품 사진 순서대로). 구역 사진을 풀고 바꿀 사진을 고르는 데 쓴다
	 */
	public record Detail(Page page, List<Fact> facts, Map<UUID, String> photoPaths) {
		public Detail {
			facts = List.copyOf(facts);
			photoPaths = Collections.unmodifiableMap(new LinkedHashMap<>(photoPaths));
		}
	}

	public record Exported(String format, String content) {
	}

	public Detail get(UserId user, UUID id) {
		var page = stored(user, id);
		var ctx = catalog.sheet(user, page.productId());
		if (page.done()) {
			// 예전 글도 화면에서는 근거를 바로잡는다. 내보내기 검수와 동시 수정 비교에는 저장 원본을 쓴다.
			var draft = PageMaterials.of(ctx, page.options()).correctCitations(page.draft(), page.locale());
			page = page.edited(draft, page.report(), page.images());
		}
		return detail(ctx, page);
	}

	private Page stored(UserId user, UUID id) {
		return store.find(user, id).orElseThrow(() -> new NotFoundException("글"));
	}

	/** 방금 고친 글처럼 이미 읽은 글에 재료를 붙인다 */
	public Detail detail(UserId user, Page page) {
		return detail(catalog.sheet(user, page.productId()), page);
	}

	private Detail detail(ProductSheet ctx, Page page) {
		var paths = new LinkedHashMap<UUID, String>();
		for (ProductSheet.Photo photo : PageMaterials.photos(ctx, page.kind())) paths.put(photo.id(), photo.storagePath());
		return new Detail(page, ctx.facts().stream().map(f -> new Fact(f.code(), f.content(), f.evidence())).toList(), paths);
	}

	/** 제품의 글 목록, 최신순. 남의 제품이면 404 */
	public List<Page> list(UserId user, UUID productId) {
		if (!catalog.exists(user, productId)) throw new NotFoundException("제품");
		return store.list(user, productId);
	}

	/**
	 * 내보내기 직전에 지금 사실로 규칙 검수를 다시 한다. 걸리면 그 결과를 저장하고 409.
	 *
	 * @param photoUrl 사진 저장 경로를 쇼핑몰에 붙여도 열리는 공개 주소로 바꾼다
	 */
	public Exported export(UserId user, UUID id, String format, Function<String, String> photoUrl) {
		var chosen = PageExport.Format.read(format);
		if (chosen == null) throw new BadRequestException("내보낼 형식은 md 또는 html로 골라주세요");
		Detail detail = detail(user, stored(user, id));
		Page page = detail.page();
		if (!page.exportable()) throw new ConflictException(page.done()
				? "검수에서 걸린 곳을 고친 뒤 내보낼 수 있어요" : "다 만들어진 글만 내보낼 수 있어요");
		// 만든 뒤에 사실·가격·금지 표현이 바뀌었을 수 있다. 저장해 둔 검수 결과를 믿지 않고 지금 사실로 다시 본다
		var materials = PageMaterials.of(catalog.sheet(user, page.productId()), page.options(), catalog.retiredFacts(user, page.productId()));
		PageReport fresh = materials.check(page.draft(), page.locale()).plus(page.report().checks());
		if (!fresh.passed()) {
			store.saveReportIfUnchanged(user, page, fresh);
			throw new ConflictException("제품 사실이 바뀌어 다시 검수했더니 걸린 곳이 있어요. 고친 뒤 내보낼 수 있어요");
		}
		String color = catalog.brandColor(user, page.brandId()).orElse(null);
		String content = chosen.write(page.kind(), page.draft(), color, section -> {
			String path = section.photoId() == null ? null : detail.photoPaths().get(section.photoId());
			return path == null ? null : photoUrl.apply(path);
		});
		return new Exported(chosen.code(), content);
	}
}
