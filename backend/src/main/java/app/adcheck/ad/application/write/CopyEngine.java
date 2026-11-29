package app.adcheck.ad.application.write;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.CopyAi;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCount;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.JobStage;
import app.adcheck.ad.domain.check.CopyFallback;
import app.adcheck.ad.domain.check.CopyQuality;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.ad.domain.check.Fallback;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.check.StyleRules;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.write.CopyNormalizer;
import app.adcheck.ad.domain.write.EngineFailure;
import app.adcheck.ad.domain.write.EngineResult;
import app.adcheck.ad.domain.write.Plan;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 제작 엔진: 기획 → 카피 → 자동 검사 → 법규 검수. 검사에 걸리면 정해진 횟수만큼 다시 쓴다. */
public class CopyEngine {

	private static final Logger log = LoggerFactory.getLogger(CopyEngine.class);
	private final CopyAi ai;
	private final int maxRetries;
	private final CopyReviewer reviewer;
	private final SlotRepair repair;
	private final EditChecker editChecker;
	private final CardRewriter cardRewriter;

	public CopyEngine(CopyAi ai, int maxRetries) {
		this.ai = ai;
		this.maxRetries = maxRetries;
		this.reviewer = new CopyReviewer(ai);
		this.repair = new SlotRepair(ai);
		this.editChecker = new EditChecker(reviewer);
		this.cardRewriter = new CardRewriter(ai, maxRetries, reviewer);
	}

	public EngineResult run(Brief brief, AdContext ctx, Consumer<JobStage> progress) {
		UsageLog usages = new UsageLog();
		List<ReviewRound> reviews = new ArrayList<>();

		if (brief.template().plansCards()) progress.accept(JobStage.PLAN);
		var planned = brief.template().plansCards() ? usages.receive(() -> ai.plan(brief, ctx))
				: new CopyAi.Planned(null, "");
		Plan plan = planned.plan();

		var retry = CopyAttempt.Retry.empty();
		var writer = new CopyAttempt(ai, maxRetries, reviewer, repair);
		for (int attempt = 0; attempt <= maxRetries; attempt++) {
			var result = writer.run(brief, ctx, planned.context(), retry, attempt, progress, usages, reviews);
			if (result.copy() != null) {
				var copy = polishStyle(result.copy(), brief, ctx, reviews, usages);
				return new EngineResult(plan, CopyNormalizer.filterCoverOptions(copy, brief, ctx), reviews, usages.list(), attempt + 1, notices(copy, brief, ctx, List.of()));
			}
			retry = result.retry();
		}
		return complete(brief, ctx, plan, retry, progress, usages, reviews);
	}

	/**
	 * 고치기 횟수를 다 썼다: 마지막 문안의 남은 문제를 코드가 종류별 정책(Fallback)으로 정리하고 법규 검수를 한 번 더 한다.
	 * 그래도 걸린 표현은 빼거나 바꾸고 "확인이 필요한 곳"으로 남긴다 (마지막 검수가 통과가 아니라 자동 게시도 하지 않는다).
	 * 정리할 수 없을 때만 쉬운 말로 실패한다.
	 */
	private EngineResult complete(Brief brief, AdContext ctx, Plan plan, CopyAttempt.Retry retry, Consumer<JobStage> progress,
			UsageLog usages, List<ReviewRound> reviews) {
		log.info("자동 검사를 {}번 모두 통과하지 못해 코드로 정리합니다 problems=\n  {}", maxRetries + 1,
				String.join("\n  ", retry.last().stream().map(Problem::feedback).toList()));
		if (retry.latest() == null)
			throw new EngineFailure(Fallback.GIVE_UP_ANSWER.failure(), retry.last(), usages.list(), reviews);
		try {
			var done = CopyFallback.complete(retry.latest(), brief, ctx, retry.last());
			progress.accept(JobStage.REVIEW);
			var issues = reviewer.review(done.brief(), ctx, done.copy(), usages);
			reviews.add(new ReviewRound(reviews.size() + 1, issues.isEmpty(), issues));
			if (!issues.isEmpty()) done = CopyFallback.complete(done.copy(), done.brief(), ctx, issues, done.notices());
			return new EngineResult(plan, CopyNormalizer.filterCoverOptions(done.copy(), done.brief(), ctx), reviews, usages.list(),
					maxRetries + 1, notices(done.copy(), done.brief(), ctx, done.notices()));
		} catch (CopyFallback.Incomplete e) {
			throw new EngineFailure(e.getMessage(), retry.last(), usages.list(), reviews);
		}
	}

	private static List<CopyNotice> notices(CopyResult copy, Brief brief, AdContext ctx, List<CopyNotice> earlier) {
		var out = new ArrayList<>(earlier);
		out.addAll(CardCount.notices(brief));
		return List.copyOf(out);
	}

	/**
	 * 사용자가 직접 고친 카피 검사.
	 *
	 * @param hard     규칙 위반 (글자 수·형식·금지 표현). 저장할 수 없다
	 * @param warnings AI 검수·말투 경고. 사용자가 확인하면 저장할 수 있다 (최종 게시 책임은 사용자)
	 */
	public record EditCheck(List<Problem> hard, List<Problem> warnings, List<LlmUsage> usages) {
	}

	public EditCheck checkEdit(Brief brief, AdContext ctx, CopyResult copy) {
		return checkEdit(brief, ctx, copy, null);
	}

	/** @param before 고치기 전 카피. 있으면 AI 티 경고는 사용자가 고친 칸에만 낸다. */
	public EditCheck checkEdit(Brief brief, AdContext ctx, CopyResult copy, CopyResult before) {
		return editChecker.checkEdit(brief, ctx, copy, before);
	}

	/** 카드 하나만 다시 쓰기 결과. */
	public record Rewrite(CopyResult copy, List<ReviewRound> reviews, List<LlmUsage> usages) {
	}

	public Rewrite rewriteCard(Brief brief, AdContext ctx, CopyResult copy, int card, String instruction) {
		return cardRewriter.rewriteCard(brief, ctx, copy, card, instruction);
	}

	/** AI 말버릇은 한 번만 고쳐 본다. 어느 단계에서든 실패하면 법규 검수를 통과한 원문을 쓴다. */
	private CopyResult polishStyle(CopyResult copy, Brief brief, AdContext ctx,
			List<ReviewRound> reviews, UsageLog usages) {
		var issues = StyleRules.check(copy.reviewCopy());
		if (issues.isEmpty()) return copy;
		try {
			var fixed = repair.fix(copy, brief, ctx, issues, SlotRepair.flagged(issues), usages);
			if (fixed == null || !CopyValidator.validate(fixed, brief, ctx).isEmpty()
					|| !CopyQuality.repetitions(fixed, ctx.product() == null ? null : ctx.product().price()).isEmpty()
					|| !StyleRules.check(fixed).isEmpty()
					|| !CopyQuality.quality(fixed, brief, ctx).isEmpty()) return copy;
			var again = reviewer.review(brief, ctx, fixed, usages);
			if (again.isEmpty()) {
				reviews.add(new ReviewRound(reviews.size() + 1, true, again));
				return fixed;
			}
		} catch (RuntimeException e) {
			// 말버릇 고치기는 다듬기일 뿐이라, 어떤 오류든 광고 제작을 실패시키지 않고 원문을 쓴다
			log.info("AI 말버릇 고치기를 마치지 못해 원문을 씁니다: {}", e.getMessage());
		}
		return copy;
	}

}
