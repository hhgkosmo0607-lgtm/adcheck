package app.adcheck.page.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.domain.check.ComplianceRules;
import app.adcheck.page.application.port.PageWriterAi;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageLanguage;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.PageRules;
import app.adcheck.page.domain.TextReview;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.RetryableFailure;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.UsageCarrying;
import app.adcheck.shared.domain.error.BadRequestException;

/**
 * 받은 글 검수: 체험단·외주가 써 온 글을 붙여 넣으면 그 제품의 확정 사실과 대조한다. 저장하지 않는다.
 * 규칙 검수의 지적은 FAIL, AI 의미 검수의 지적은 확인 권장(CHECK)으로만 붙인다.
 */
public class ReviewText {

	private final CatalogReader catalog;
	private final PageWriterAi ai;
	private final AiUsageStore usage;

	public ReviewText(CatalogReader catalog, PageWriterAi ai, AiUsageStore usage) {
		this.catalog = catalog;
		this.ai = ai;
		this.usage = usage;
	}

	/**
	 * @param sponsored 협찬·광고 글인지. 맞으면 광고 표시 문구가 있는지도 본다
	 */
	public TextReview.Result review(UserId user, UUID productId, String text, boolean sponsored) {
		if (text == null || text.isBlank()) throw new BadRequestException("검수할 글을 붙여 넣어주세요");
		if (text.codePointCount(0, text.length()) > TextReview.MAX_CHARS)
			throw new BadRequestException("한 번에 " + TextReview.MAX_CHARS + "자까지 검수할 수 있어요. 글을 나눠서 넣어주세요");
		// 남의 제품·없는 제품이면 여기서 404
		var ctx = catalog.context(user, productId);
		if (ctx.facts().isEmpty()) throw new BadRequestException("제품의 확정된 사실을 하나 이상 등록한 뒤 검수해주세요");
		var materials = PageMaterials.of(ctx, new PageOptions(true, null, null), catalog.retiredFacts(user, productId));
		PageDraft draft = TextReview.draft(ctx.product().name(), text);
		var findings = new ArrayList<>(new TextReview(PageLanguage.of(Page.KOREAN)).check(draft, sponsored, materials.grounds(),
				ctx.brand().forbiddenTerms(), ComplianceRules::medicalTerms));
		findings.addAll(meaning(user, productId, materials, draft));
		return TextReview.result(draft, findings);
	}

	/** AI 의미 검수. 글에 실제로 있는 문장을 인용한 지적만 CHECK로 남긴다. AI가 답하지 못해도 규칙 검수 결과는 돌려준다 */
	private List<Finding> meaning(UserId user, UUID productId, PageMaterials materials, PageDraft draft) {
		var usages = new ArrayList<LlmUsage>();
		try {
			var reviewed = ai.review(materials.context(), draft);
			usages.addAll(reviewed.usages());
			usage.record(user, null, null, productId, usages, Outcome.SUCCEEDED);
			var out = new ArrayList<Finding>();
			for (var remark : reviewed.remarks()) PageRules.meaning(draft, remark.sentence(), remark.problem()).ifPresent(out::add);
			return out;
		} catch (RuntimeException e) {
			// 검수 호출이 실패해도 요금이 나갔을 수 있으므로 실패한 시도를 남긴다
			var failed = UsageCarrying.of(e);
			if (!failed.isEmpty()) usage.record(user, null, null, productId, failed, Outcome.FAILED);
			if (!(e instanceof RetryableFailure)) throw e;
			return List.of(PageRules.reviewSkipped());
		}
	}
}
