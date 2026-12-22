package app.adcheck.page.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.application.port.PageWriterAi;
import app.adcheck.page.domain.Dropped;
import app.adcheck.page.domain.FactLock;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageAssembly;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageLanguage;
import app.adcheck.page.domain.PageReport;
import app.adcheck.page.domain.PageRules;
import app.adcheck.page.domain.PageStage;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.RetryableFailure;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.UsageCarrying;

/**
 * 글 한 편 만들기: 쓰기 → 사실 잠금 → 규칙 검수 → 걸린 블록 한 번 다시 쓰기 → 필수 고지 붙이기 → AI 의미 검수 → (상세페이지) 그리기 → 저장.
 * 같은 글로 다시 불려도 처음부터 다시 만들어 덮어쓴다.
 */
public class MakePage {

	private final PageStore store;
	private final ProductSheets catalog;
	private final PageWriterAi ai;
	private final PageImages images;
	private final BlogPhotos blogPhotos;
	private final AiUsageStore usage;

	public MakePage(PageStore store, ProductSheets catalog, PageWriterAi ai, PageImages images, AiUsageStore usage, BlogPhotos blogPhotos) {
		this.store = store;
		this.catalog = catalog;
		this.ai = ai;
		this.images = images;
		this.blogPhotos = blogPhotos;
		this.usage = usage;
	}

	/** @return 만든 글. 만들기 전이나 만드는 사이 지워졌으면 null (호출하는 쪽이 크레딧을 돌려준다) */
	public Page make(UserId user, UUID pageId, Consumer<PageStage> progress) {
		Page page = store.find(user, pageId).orElse(null);
		if (page == null) return null;
		var usages = new ArrayList<LlmUsage>();
		try {
			Page done = build(user, page, usages, progress);
			boolean kept = false;
			try {
				kept = store.save(user, done);
			} finally {
				// 회수당해 저장하지 못했으면(JobLeaseLost) 이번에 그린 것만 지운다. 지금 글의 이미지는 건드리지 않는다
				images.settle(page.images(), done.images(), kept);
			}
			usage.record(user, null, null, page.productId(), usages, Outcome.SUCCEEDED);
			return kept ? done : null;
		} catch (RuntimeException e) {
			// 쓰기·다시 쓰기 호출이 실패했으면 그 시도의 줄도 남긴다 (요금이 나갔을 수 있다)
			usages.addAll(UsageCarrying.of(e));
			usage.record(user, null, null, page.productId(), usages, Outcome.FAILED);
			throw e;
		}
	}

	/** 작업이 끝내 실패했을 때 글에 실패 문구를 남긴다 */
	public void failed(UserId user, UUID pageId, String reason) {
		store.find(user, pageId).ifPresent(page -> store.save(user, page.failed(reason)));
	}

	private Page build(UserId user, Page page, List<LlmUsage> usages, Consumer<PageStage> progress) {
		var materials = PageMaterials.of(catalog.sheet(user, page.productId()), page.options(),
				catalog.retiredFacts(user, page.productId()));
		var ctx = materials.context();
		String fallbackTitle = ctx.product().name();
		var lock = new FactLock(PageLanguage.of(page.locale()));
		var dropped = new ArrayList<Dropped>();

		stage(user, page, PageStage.WRITE, progress);
		var written = ai.write(page.kind(), ctx, page.options());
		usages.addAll(written.usages());

		stage(user, page, PageStage.LOCK, progress);
		PageDraft draft = PageAssembly.arrange(page.kind(), page.options().layout(), written.draft(), materials.product(), page.options().includePrice(),
				page.kind().rendered() ? materials.photoIds(page.kind()) : List.of());
		draft = keep(lock.lock(draft, materials.grounds(), fallbackTitle), dropped);
		PageReport report = materials.check(draft, page.locale());
		// 코드가 채운 구역(전성분·상세 정보 등)은 AI에 다시 쓰게 하지 않는다. 걸리면 실패로 남겨 셀러가 원본을 고치게 한다
		PageDraft locked = draft;
		List<Finding> onBlocks = report.failures().stream().filter(f -> f.onBlock() && !locked.filledByCode(f.sectionIndex())).toList();
		if (!onBlocks.isEmpty()) {
			// 걸린 블록만 한 번 다시 쓰게 한다. 다시 쓴 글도 사실 잠금을 거친다
			var repaired = ai.repair(ctx, draft, onBlocks);
			usages.addAll(repaired.usages());
			for (var fix : repaired.fixes()) {
				boolean wasFailing = onBlocks.stream().anyMatch(f -> f.sectionIndex() == fix.sectionIndex() && f.blockIndex() == fix.blockIndex());
				if (wasFailing && !draft.filledByCode(fix.sectionIndex()) && draft.block(fix.sectionIndex(), fix.blockIndex()).isPresent())
					draft = draft.withBlock(fix.sectionIndex(), fix.blockIndex(), fix.block());
			}
			draft = keep(lock.lock(draft, materials.grounds(), fallbackTitle), dropped);
			report = materials.check(draft, page.locale());
		}
		if (!report.passed()) {
			// 그래도 걸린 곳은 뺀다 (코드가 채운 구역은 빼지 않으므로 그 지적은 실패로 남는다)
			draft = keep(FactLock.dropFailed(draft, report, fallbackTitle), dropped);
			report = materials.check(draft, page.locale());
		}
		// 가격 넣기를 골랐는데 블로그 글에 가격이 없으면 코드가 한 줄 붙인다 (남은 글이 없으면 붙이지 않는다)
		PageDraft priced = PageAssembly.withPrice(page.kind(), draft, materials.product().price(), page.options().includePrice());
		if (priced != draft) {
			draft = priced;
			report = materials.check(draft, page.locale());
		}
		// 필수 고지는 AI가 쓰지 않는다. 사실 잠금이 끝난 글에 코드가 그대로 붙인다 (남은 글이 없으면 붙이지 않는다)
		if (!draft.sections().isEmpty() && !page.options().notices().isEmpty()) {
			draft = PageAssembly.withNotices(page.kind(), draft, page.options().notices());
			report = materials.check(draft, page.locale());
		}

		stage(user, page, PageStage.REVIEW, progress);
		report = report.plus(meaning(ctx, draft, usages));

		List<String> paths = List.of();
		if (page.kind().rendered()) {
			stage(user, page, PageStage.RENDER, progress);
			paths = images.draw(user, page.id(), page.kind(), draft, materials);
		} else {
			draft = blogPhotos.fill(PageAssembly.placePhotos(draft, materials.photoIds(page.kind())));
		}
		return page.finished(draft, report, dropped, paths);
	}

	/** AI 의미 검수. 글에 실제로 있는 문장을 인용한 지적만 CHECK로 남긴다. 검수를 못 해도 글은 완성한다 */
	private List<Finding> meaning(ProductSheet ctx, PageDraft draft, List<LlmUsage> usages) {
		if (draft.sections().isEmpty()) return List.of();
		try {
			var reviewed = ai.review(ctx, draft);
			usages.addAll(reviewed.usages());
			var out = new ArrayList<Finding>();
			for (var remark : reviewed.remarks()) PageRules.meaning(draft, remark.sentence(), remark.problem()).ifPresent(out::add);
			return out;
		} catch (RuntimeException e) {
			if (!(e instanceof RetryableFailure)) throw e; // 사용량 줄은 make가 실패로 남긴다
			usages.addAll(UsageCarrying.of(e));
			return List.of(PageRules.reviewSkipped());
		}
	}

	private static PageDraft keep(FactLock.Locked locked, List<Dropped> dropped) {
		dropped.addAll(locked.dropped());
		return locked.draft();
	}

	private void stage(UserId user, Page page, PageStage stage, Consumer<PageStage> progress) {
		store.save(user, page.running(stage));
		progress.accept(stage);
	}
}
