package app.briefly.ad.domain.check;

import java.util.List;

import app.briefly.ad.domain.context.AdFact;

/** 한 칸의 원문·검사용 문장·근거 사실. 모든 규칙이 같은 값을 쓴다. */
record Checked(int card, String slot, String text, String lower, String withoutNames, List<AdFact> allowedBy) {
	Checked {
		allowedBy = allowedBy == null ? null : List.copyOf(allowedBy);
	}

	Problem issue(String rule, String reason) {
		return Problem.compliance(card, slot, text, rule, reason, null);
	}
}
