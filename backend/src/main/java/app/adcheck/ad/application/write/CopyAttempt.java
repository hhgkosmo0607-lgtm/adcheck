package app.adcheck.ad.application.write;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.application.port.CopyAi;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.JobStage;
import app.adcheck.ad.domain.check.CopyRevision;
import app.adcheck.ad.domain.check.CopyRule;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.write.CatalogCardCopy;
import app.adcheck.ad.domain.write.CopyNormalizer;
import app.adcheck.ad.domain.write.CoverCandidate;
import app.adcheck.ad.domain.write.ReviewRound;

/** 한 번의 문안 작성·자동 수정·법규 재검수를 맡는다. */
final class CopyAttempt {
	private static final Logger log = LoggerFactory.getLogger(CopyAttempt.class);
	private final CopyAi ai;
	private final int maxRetries;
	private final CopyReviewer reviewer;
	private final SlotRepair repair;

	CopyAttempt(CopyAi ai, int maxRetries, CopyReviewer reviewer, SlotRepair repair) {
		this.ai = ai;
		this.maxRetries = maxRetries;
		this.reviewer = reviewer;
		this.repair = repair;
	}

	Outcome run(Brief brief, AdContext ctx, String context, Retry retry, int attempt,
			Consumer<JobStage> progress, UsageLog usages, List<ReviewRound> reviews) {
		progress.accept(JobStage.COPY);
		CopyResult copy;
        List<CoverCandidate> candidates = List.of();
		try {
			if (retry.retained() != null) {
				copy = new CopyRevision(retry.retained(), retry.last())
					.accept(repair.fix(retry.retained(), brief, ctx, retry.last(), retry.avoid(), usages), brief, ctx).copy();
				retry = retry.withRetained(null);
			} else {
				var currentFeedback = retry.feedback();
				var draft = usages.receive(() -> ai.draft(brief, ctx, context, currentFeedback));
                candidates = draft.candidates();
                copy = CopyNormalizer.filterCoverOptions(CopyNormalizer.normalize(draft.copy(), brief, ctx), brief, ctx);
			}
		} catch (AiFailure.BadAnswer e) {
			return Outcome.retry(retry.withProblems(List.of(Problem.format(0, null, CopyRule.JSON_FORMAT, e.getMessage())), retry.retained(), retry.latest()));
		}

		copy = CatalogCardCopy.fill(copy, brief, ctx);

		var revision = new AutomaticCopyRepair(repair, maxRetries).repair(copy, brief, ctx, usages);
		copy = revision.copy();
		var last = revision.problems();
		if (revision.repairable()) {
			// 형식 오류는 전체를 다시 쓰고, 품질 문제만 남았으면 다음 시도에도 걸린 칸만 고친다.
			return Outcome.retry(retry.withProblems(last, CopyValidator.validate(copy, brief, ctx).isEmpty() ? copy : null, copy));
		}
		if (!last.isEmpty()) {
			var next = retry.withProblems(last, new CopyRevision(copy, last).repairable() ? copy : retry.retained(), copy);
			log.info("자동 검사 실패 attempt={} problems={}\n  {}", attempt, last.size(), String.join("\n  ", next.feedback()));
			return Outcome.retry(next);
		}

		progress.accept(JobStage.REVIEW);
		List<Problem> issues = reviewer.review(brief, ctx, copy, usages);
		reviews.add(new ReviewRound(reviews.size() + 1, issues.isEmpty(), issues));
		if (issues.isEmpty()) {
			return Outcome.passed(new CoverSelector(ai).select(copy, candidates, brief, ctx, usages));
		}
		log.info("법규 검수 걸림 attempt={} issues={}\n  {}", attempt, issues.size(),
				String.join("\n  ", issues.stream().map(Problem::feedback).toList()));
		retry = retry.withAvoid(issues);
		// 지적받은 칸만 고쳐서 한 번 더 검수한다. 전체를 다시 쓰면 같은 표현을 되풀이하는 경우가 많다
		CopyResult proposed = repair.fix(copy, brief, ctx, issues, retry.avoid(), usages);
		CopyResult fixed = proposed == null ? null : new CopyRevision(copy, issues).accept(proposed, brief, ctx).copy();
		if (fixed != null && CopyValidator.validate(fixed, brief, ctx).isEmpty()) {
			List<Problem> again = reviewer.review(brief, ctx, fixed, usages);
			reviews.add(new ReviewRound(reviews.size() + 1, again.isEmpty(), again));
			log.info("검수 걸린 칸만 고치기 attempt={} before={} after={}", attempt, issues.size(), again.size());
			if (again.isEmpty()) {
				return Outcome.passed(new CoverSelector(ai).select(fixed, candidates, brief, ctx, usages));
			}
			issues = again;
			retry = retry.withAvoid(again);
		}
		var saved = fixed != null && CopyValidator.validate(fixed, brief, ctx).isEmpty() ? fixed : copy;
		var next = retry.withProblems(issues, new CopyRevision(saved, issues).repairable() ? saved : retry.retained(), saved);
		var feedback = new ArrayList<>(next.feedback());
		feedback.add("이번 광고에서 지금까지 지적된 표현은 어떤 형태로도 다시 쓰지 않는다: " + String.join(" / ", next.avoid()));
		return Outcome.retry(next.withFeedback(feedback));
	}

	/** 문안이 있으면 성공, 없으면 다음 시도로 넘긴다. */
	record Outcome(CopyResult copy, Retry retry) {
		static Outcome passed(CopyResult copy) { return new Outcome(copy, null); }
		static Outcome retry(Retry retry) { return new Outcome(null, retry); }
	}

	/**
	 * 시도 사이에 보존할 문안·문제·피드백·피할 표현. 순서를 유지한 사본만 만든다.
	 *
	 * @param latest 마지막으로 만든 문안 (last 문제가 가리키는 문안). 시도를 다 쓰면 엔진이 이 문안을 코드로 정리한다
	 */
	record Retry(List<String> feedback, List<Problem> last, CopyResult retained, List<String> avoid, CopyResult latest) {
		Retry {
			feedback = List.copyOf(feedback);
			last = List.copyOf(last);
			avoid = List.copyOf(avoid);
		}
		static Retry empty() { return new Retry(List.of(), List.of(), null, List.of(), null); }
		Retry withRetained(CopyResult copy) { return new Retry(feedback, last, copy, avoid, latest); }
		Retry withProblems(List<Problem> problems, CopyResult copy, CopyResult latestCopy) {
			return new Retry(problems.stream().map(Problem::feedback).toList(), problems, copy, avoid, latestCopy);
		}
		Retry withFeedback(List<String> next) { return new Retry(next, last, retained, avoid, latest); }
		Retry withAvoid(List<Problem> issues) {
			var expressions = new LinkedHashSet<>(avoid);
			expressions.addAll(SlotRepair.flagged(issues));
			return new Retry(feedback, last, retained, List.copyOf(expressions), latest);
		}
	}
}
