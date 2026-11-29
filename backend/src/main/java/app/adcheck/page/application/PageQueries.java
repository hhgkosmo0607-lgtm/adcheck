package app.adcheck.page.application;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.domain.context.AdPhoto;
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
	private final CatalogReader catalog;

	public PageQueries(PageStore store, CatalogReader catalog) {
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
		return detail(user, store.find(user, id).orElseThrow(() -> new NotFoundException("글")));
	}

	/** 방금 고친 글처럼 이미 읽은 글에 재료를 붙인다 */
	public Detail detail(UserId user, Page page) {
		var ctx = catalog.context(user, page.productId());
		var paths = new LinkedHashMap<UUID, String>();
		for (AdPhoto photo : ctx.photos()) paths.put(photo.id(), photo.storagePath());
		return new Detail(page, ctx.facts().stream().map(f -> new Fact(f.code(), f.content(), f.evidence())).toList(), paths);
	}

	/** 제품의 글 목록, 최신순. 남의 제품이면 404 */
	public List<Page> list(UserId user, UUID productId) {
		catalog.findProduct(user, productId).orElseThrow(() -> new NotFoundException("제품"));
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
		Detail detail = get(user, id);
		Page page = detail.page();
		if (!page.exportable()) throw new ConflictException(page.done()
				? "검수에서 걸린 곳을 고친 뒤 내보낼 수 있어요" : "다 만들어진 글만 내보낼 수 있어요");
		// 만든 뒤에 사실·가격·금지 표현이 바뀌었을 수 있다. 저장해 둔 검수 결과를 믿지 않고 지금 사실로 다시 본다
		var materials = PageMaterials.of(catalog.context(user, page.productId()), page.options(), catalog.retiredFacts(user, page.productId()));
		PageReport fresh = materials.check(page.draft(), page.locale()).plus(page.report().checks());
		if (!fresh.passed()) {
			store.save(user, page.edited(page.draft(), fresh, page.images()));
			throw new ConflictException("제품 사실이 바뀌어 다시 검수했더니 걸린 곳이 있어요. 고친 뒤 내보낼 수 있어요");
		}
		var design = catalog.findBrand(user, page.brandId()).map(b -> b.design()).orElse(null);
		String content = chosen.write(page.kind(), page.draft(), design == null ? null : design.primaryColor(), section -> {
			String path = section.photoId() == null ? null : detail.photoPaths().get(section.photoId());
			return path == null ? null : photoUrl.apply(path);
		});
		return new Exported(chosen.code(), content);
	}
}
