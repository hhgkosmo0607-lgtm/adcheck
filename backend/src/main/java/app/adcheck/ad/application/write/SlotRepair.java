package app.adcheck.ad.application.write;

import java.util.Collection;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.application.port.CopyAi;
import app.adcheck.ad.application.port.CopyAi.SlotChange;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.write.SlotRepairPlan;

/** 지적된 칸의 수정 요청을 AI에 보내고 사용량과 실패를 처리한다. */
final class SlotRepair {
	private static final Logger log = LoggerFactory.getLogger(SlotRepair.class);
	private final CopyAi ai;

	SlotRepair(CopyAi ai) { this.ai = ai; }

	static List<String> flagged(List<Problem> issues) { return SlotRepairPlan.flagged(issues); }

	CopyResult fix(CopyResult copy, Brief brief, AdContext ctx, List<Problem> issues,
			Collection<String> avoid, UsageLog usages) {
		var plan = SlotRepairPlan.forIssues(copy, brief, issues);
		if (plan.lines().isEmpty()) return null;
		try {
			var changes = usages.receive(() -> ai.fix(brief, ctx, copy, plan.lines(), List.copyOf(avoid)));
			return plan.apply(copy, brief, ctx, issues, new SlotRepairPlan.Changes(
					changes.slots().stream().map(SlotRepair::value).toList(), changes.caption(), changes.hashtags()));
		} catch (AiFailure e) {
			log.info("검수 걸린 칸 고치기 실패: {}", e.getMessage());
			return null;
		}
	}

	CopyResult shorten(CopyResult copy, Brief brief, List<Problem> problems, UsageLog usages) {
		var lines = SlotRepairPlan.shortenLines(copy, brief, problems);
		try {
			var changes = usages.receive(() -> ai.shorten(lines));
			if (changes == null) return null;
			return SlotRepairPlan.applyShortened(copy, problems, changes.stream().map(SlotRepair::value).toList());
		} catch (AiFailure e) {
			log.info("넘친 칸 줄이기 실패: {}", e.getMessage());
			return null;
		}
	}

	private static SlotRepairPlan.Change value(SlotChange change) {
		return new SlotRepairPlan.Change(change.card(), change.slot(), change.text(), change.factIds());
	}
}
