package app.briefly.page.application;

import java.util.ArrayList;
import java.util.UUID;

import app.briefly.ad.application.port.CatalogReader;
import app.briefly.page.application.port.PageStore;
import app.briefly.page.domain.Finding;
import app.briefly.page.domain.Page;
import app.briefly.page.domain.PageDraft;
import app.briefly.page.domain.PageReport;
import app.briefly.page.domain.PageRules;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;
import app.briefly.shared.domain.error.ConflictException;
import app.briefly.shared.domain.error.NotFoundException;

/** 블록 하나를 고치거나 지운다. 규칙 검수를 다시 돌리고, 상세페이지는 이미지도 다시 그린다. */
public class EditPage {

	static final int MAX_TEXT = 2000;

	private final PageStore store;
	private final CatalogReader catalog;
	private final PageImages images;

	public EditPage(PageStore store, CatalogReader catalog, PageImages images) {
		this.store = store;
		this.catalog = catalog;
		this.images = images;
	}

	/**
	 * @param text   고친 글. 지울 때는 없어도 된다
	 * @param remove true면 블록을 지운다
	 */
	public Page edit(UserId user, UUID id, int sectionIndex, int blockIndex, String text, boolean remove) {
		Page page = store.find(user, id).orElseThrow(() -> new NotFoundException("글"));
		if (!page.done()) throw new ConflictException("다 만들어진 글만 고칠 수 있어요");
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
		var materials = PageMaterials.of(catalog.context(user, page.productId()), page.options(),
				catalog.retiredFacts(user, page.productId()));
		PageReport report = materials.check(draft, page.locale());
		// AI 의미 검수의 표시는 인용한 문장이 글에 그대로 남아 있을 때만 이어 간다 (자리는 다시 찾는다)
		var carried = new ArrayList<Finding>();
		for (Finding old : page.report().checks()) {
			if (old.found() == null) carried.add(old);
			else PageRules.meaning(draft, old.found(), old.message()).ifPresent(carried::add);
		}
		var paths = page.kind().rendered() ? images.draw(user, page.id(), page.kind(), draft, materials) : page.images();
		Page edited = page.edited(draft, report.plus(carried), paths);
		store.save(user, edited);
		return edited;
	}
}
