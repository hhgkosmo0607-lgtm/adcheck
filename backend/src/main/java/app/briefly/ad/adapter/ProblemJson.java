package app.briefly.ad.adapter;

import io.swagger.v3.oas.annotations.media.Schema;

import app.briefly.ad.domain.check.CopyRule;
import app.briefly.ad.domain.check.Problem;

/** API와 DB가 함께 쓰는 기존 문제 JSON. 도메인의 enum은 밖으로 내보내지 않는다. */
@Schema(name = "Problem")
public record ProblemJson(Problem.Kind kind, int card, String slot, String text, String rule, String reason, String suggestion) {
	public static ProblemJson of(Problem p) {
		return new ProblemJson(p.kind(), p.card(), p.slot(), p.text(), p.ruleLabel(), p.reason(), p.suggestion());
	}

	public Problem toDomain() {
		return kind == Problem.Kind.COMPLIANCE ? Problem.compliance(card, slot, text, rule, reason, suggestion)
				: new Problem(kind, card, slot, text, CopyRule.fromLabel(rule), rule, reason, suggestion);
	}
}
