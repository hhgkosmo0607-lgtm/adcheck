package app.briefly.ad.application.write;

import java.util.ArrayList;
import java.util.List;

import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.check.CopyQuality;
import app.briefly.ad.domain.check.CopyRevision;
import app.briefly.ad.domain.check.CopyRule;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.write.CopyNormalizer;

/** 자동 검사에 걸린 칸만 제한된 횟수로 고친다. 줄이기가 안 되면 문제 설명을 붙인 부분 수정을 쓴다. */
final class AutomaticCopyRepair {
	private final SlotRepair repair;
	private final int limit;

	AutomaticCopyRepair(SlotRepair repair, int limit) {
		this.repair = repair;
		this.limit = Math.max(1, limit);
	}

	/**
	 * 저장 규칙(형식·근거·길이)은 한도까지 고친다. 문장 품질(반복·말투·번역투)은 한 번만 다듬고,
	 * 그래도 남으면 그 문안을 그대로 쓴다 (품질 때문에 고칠 기회를 다 쓰거나 실패·안내를 띄우지 않는다).
	 */
	CopyRevision repair(CopyResult copy, Brief brief, AdContext ctx, UsageLog usages) {
		boolean polished = false;
		var revision = revision(copy, brief, ctx, true);
		for (int round = 0; round < limit && revision.repairable(); round++) {
			boolean qualityOnly = CopyValidator.validate(revision.copy(), brief, ctx).isEmpty();
			if (qualityOnly) polished = true;
			var proposed = round == 0 && revision.problems().stream().allMatch(p -> p.rule() == CopyRule.LENGTH)
					? repair.shorten(revision.copy(), brief, revision.problems(), usages)
					: repair.fix(revision.copy(), brief, ctx, revision.problems(), List.of(), usages);
			revision = revision(revision.accept(proposed, brief, ctx).copy(), brief, ctx, !polished);
		}
		return revision;
	}

	private static CopyRevision revision(CopyResult copy, Brief brief, AdContext ctx, boolean withQuality) {
		var problems = new ArrayList<>(CopyValidator.validate(copy, brief, ctx));
		if (problems.isEmpty() && withQuality) problems.addAll(CopyQuality.quality(copy, brief, ctx));
		return new CopyRevision(copy, problems);
	}
}
