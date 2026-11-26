package app.briefly.ad.application.write;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.check.ComplianceRules;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.check.StyleRules;
import app.briefly.ad.domain.context.AdContext;

/** 사용자가 고친 카피의 저장 불가 문제와 경고를 나눈다. */
final class EditChecker {

	private final CopyReviewer reviewer;

	EditChecker(CopyReviewer reviewer) {
		this.reviewer = reviewer;
	}

	/** @param before 고치기 전 카피. 있으면 AI 티 경고는 사용자가 고친 칸에만 낸다 (안 고친 칸 때문에 확인을 묻지 않게) */
	CopyEngine.EditCheck checkEdit(Brief brief, AdContext ctx, CopyResult copy, CopyResult before) {
		UsageLog usages = new UsageLog();
		List<Problem> hard = new ArrayList<>(CopyValidator.validate(copy, brief, ctx));
		hard.addAll(ComplianceRules.check(copy.reviewCopy(), ctx, brief.genre()));
		// 규칙에서 이미 걸렸으면 AI 검수는 부르지 않는다 (고친 뒤 다시 검사)
		List<Problem> warnings = new ArrayList<>(StyleRules.check(copy.reviewCopy()).stream()
				.filter(p -> before == null || !Objects.equals(slotText(before, p), slotText(copy, p))).toList());
		if (hard.isEmpty()) warnings.addAll(reviewer.aiReview(brief, ctx, copy, usages));
		return new CopyEngine.EditCheck(hard, warnings, usages.list());
	}

	/** 문제가 가리키는 칸의 글 (캡션은 card 0) */
	private static String slotText(CopyResult copy, Problem p) {
		if (p.card() == 0) return "hashtags".equals(p.slot()) ? String.valueOf(copy.hashtags()) : copy.caption();
		return copy.cards().stream().filter(c -> c.index() == p.card()).findFirst()
				.map(c -> p.slot() == null ? c.toString() : c.text(p.slot())).orElse(null);
	}

}
