package app.adcheck.page.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageReport;
import app.adcheck.page.domain.PageRules;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;

/**
 * 다 만든 글 고치기: 블록 하나 고치기·지우기, 구역 순서 바꾸기·지우기·사진 바꾸기, 글은 그대로 두고 다시 검수하기.
 * 고칠 때마다 규칙 검수를 다시 돌리고, 상세페이지는 이미지도 다시 그린다.
 */
public class EditPage {

	static final int MAX_TEXT = 2000;

	private final PageStore store;
	private final ProductSheets catalog;
	private final PageImages images;
	private final BlogPhotos blogPhotos;

	public EditPage(PageStore store, ProductSheets catalog, PageImages images, BlogPhotos blogPhotos) {
		this.store = store;
		this.catalog = catalog;
		this.images = images;
		this.blogPhotos = blogPhotos;
	}

	/**
	 * @param text   고친 글. 지울 때는 없어도 된다
	 * @param remove true면 블록을 지운다
	 */
	public Page edit(UserId user, UUID id, int sectionIndex, int blockIndex, String text, boolean remove) {
		Page page = editable(user, id);
		var block = page.draft().block(sectionIndex, blockIndex).orElseThrow(() -> new BadRequestException("고칠 곳을 찾을 수 없어요"));
		PageDraft draft;
		if (remove) {
			draft = page.draft().withoutBlock(sectionIndex, blockIndex);
		} else {
			if (text == null || text.isBlank()) throw new BadRequestException("고친 글을 적어주세요");
			if (text.codePointCount(0, text.length()) > MAX_TEXT) throw new BadRequestException("한 블록은 " + MAX_TEXT + "자까지 적을 수 있어요");
			if (block.type().specRow() && !text.contains("|")) throw new BadRequestException("표의 줄은 '이름|값' 모양으로 적어주세요");
			draft = page.draft().withBlock(sectionIndex, blockIndex, block.withText(text));
		}
		return save(user, page, draft);
	}

	/**
	 * 구역 순서를 바꾼다.
	 *
	 * @param order 새 순서. i번째 값은 새 i번째 자리에 놓을 지금 구역의 순번 (모든 구역을 한 번씩)
	 */
	public Page reorder(UserId user, UUID id, List<Integer> order) {
		Page page = editable(user, id);
		PageDraft draft = page.draft().reordered(order)
				.orElseThrow(() -> new BadRequestException("구역 순서가 맞지 않아요. 화면을 새로 고친 뒤 다시 해 주세요"));
		return save(user, page, draft);
	}

	/** 구역 하나를 지운다. 필수 고지가 든 구역과 하나뿐인 구역은 지우지 않는다 */
	public Page removeSection(UserId user, UUID id, int sectionIndex) {
		Page page = editable(user, id);
		var section = page.draft().section(sectionIndex).orElseThrow(() -> new BadRequestException("지울 구역을 찾을 수 없어요"));
		if (section.hasNotice()) throw new BadRequestException("필수 고지가 든 구역은 지울 수 없어요");
		if (page.draft().sections().size() == 1) throw new BadRequestException("구역이 하나뿐이라 지울 수 없어요");
		return save(user, page, page.draft().withoutSection(sectionIndex));
	}

	/**
	 * 구역의 사진을 바꾸거나 뺀다.
	 *
	 * @param photoId 이 제품의 사진. null이면 사진을 뺀다
	 */
	public Page changePhoto(UserId user, UUID id, int sectionIndex, UUID photoId) {
		Page page = editable(user, id);
		var section = page.draft().section(sectionIndex).orElseThrow(() -> new BadRequestException("사진을 바꿀 구역을 찾을 수 없어요"));
		if (photoId != null && PageMaterials.photos(catalog.sheet(user, page.productId()), page.kind()).stream().noneMatch(p -> p.id().equals(photoId)))
			throw new BadRequestException("이 제품의 사진이 아니에요");
		return save(user, page, page.draft().withSection(sectionIndex, section.withPhoto(photoId)));
	}

	/** 기존 참고 이미지만 바꾼다. 검색이 실패하거나 다른 후보가 없으면 저장하지 않는다. */
	public Page anotherStockPhoto(UserId user, UUID id, int index) {
		Page page = editable(user, id);
		var section = page.draft().section(index).orElseThrow(() -> new BadRequestException("구역을 찾을 수 없어요"));
		if (page.kind().rendered() || index == 0 || section.stockPhoto() == null)
			throw new BadRequestException("참고 이미지가 있는 블로그 구역만 바꿀 수 있어요");
		var next = blogPhotos.another(page.draft(), index)
				.orElseThrow(() -> new BadRequestException("다른 참고 이미지를 찾지 못했어요. 지금 사진을 유지해요"));
		return save(user, page, page.draft().withSection(index, section.withStock(next)));
	}

	/**
	 * 글은 그대로 두고 지금 사실·금지 표현으로 규칙 검수를 다시 한다. 셀러가 원본을 바로잡은 뒤 저장된 실패를 풀 때 쓴다.
	 * AI를 부르지 않고 크레딧도 쓰지 않는다 (상세페이지는 다시 그린다).
	 */
	public Page recheck(UserId user, UUID id) {
		Page page = editable(user, id);
		return save(user, page, page.draft());
	}

	private Page editable(UserId user, UUID id) {
		Page page = store.find(user, id).orElseThrow(() -> new NotFoundException("글"));
		if (!page.done()) throw new ConflictException("다 만들어진 글만 고칠 수 있어요");
		return page;
	}

	/** 바뀐 초안으로 규칙 검수를 다시 하고 (상세페이지는 다시 그려) 저장한다 */
	private Page save(UserId user, Page page, PageDraft draft) {
		var materials = PageMaterials.of(catalog.sheet(user, page.productId()), page.options(),
				catalog.retiredFacts(user, page.productId()));
		draft = materials.correctCitations(draft, page.locale());
		PageReport report = materials.check(draft, page.locale());
		// AI 의미 검수의 표시는 인용한 문장이 글에 그대로 남아 있을 때만 이어 간다 (자리는 다시 찾는다)
		var carried = new ArrayList<Finding>();
		for (Finding old : page.report().checks()) {
			if (old.found() == null) carried.add(old);
			else PageRules.meaning(draft, old.found(), old.message()).ifPresent(carried::add);
		}
		var paths = page.kind().rendered() ? images.draw(user, page.id(), page.kind(), draft, materials) : page.images();
		Page edited = page.edited(draft, report.plus(carried), paths);
		boolean saved = false;
		try {
			saved = store.save(user, edited);
		} finally {
			images.settle(page.images(), paths, saved);
		}
		if (!saved) throw new NotFoundException("글");
		return edited;
	}
}
