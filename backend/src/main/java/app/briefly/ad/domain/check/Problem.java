package app.briefly.ad.domain.check;

/**
 * 자동 검사·법규 검수에서 걸린 문제 하나.
 *
 * @param card 카드 번호 (1부터). 캡션·해시태그·전체 문제면 0
 * @param slot 칸 이름, caption, hashtags 또는 null
 * @param rule 자동 검사 규칙 또는 법규 검수
 * @param ruleName 법규 검수의 원래 이름. 자동 검사는 enum의 화면 이름을 쓴다
 */
public record Problem(Kind kind, int card, String slot, String text, CopyRule rule, String ruleName, String reason, String suggestion) {

	public Problem {
		if (rule == null) throw new IllegalArgumentException("검사 규칙이 필요합니다");
		ruleName = (rule == CopyRule.COMPLIANCE || rule == CopyRule.LEGACY) ? ruleName : null;
	}

	public Problem(Kind kind, int card, String slot, String text, CopyRule rule, String reason, String suggestion) {
		this(kind, card, slot, text, rule, null, reason, suggestion);
	}

	public static Problem compliance(int card, String slot, String text, String name, String reason, String suggestion) {
		return new Problem(Kind.COMPLIANCE, card, slot, text, CopyRule.COMPLIANCE, name, reason, suggestion);
	}

	public String ruleLabel() { return (rule == CopyRule.COMPLIANCE || rule == CopyRule.LEGACY) ? ruleName : rule.label(); }

	public enum Kind {
		/** 형식·길이·근거 같은 자동 검사 */
		FORMAT,
		/** 법규 검수 */
		COMPLIANCE
	}

	public static Problem format(int card, String slot, CopyRule rule, String reason) {
		return new Problem(Kind.FORMAT, card, slot, null, rule, null, reason, null);
	}

	/** @param needed 이 칸에 꼭 들어가야 하는 글이나 사실 번호. 고치기 횟수를 다 쓰면 코드가 이 값으로 채운다 */
	public static Problem format(int card, String slot, CopyRule rule, String reason, String needed) {
		return new Problem(Kind.FORMAT, card, slot, null, rule, null, reason, needed);
	}

	/** AI에게 돌려줄 한 줄 설명 */
	public String feedback() {
		String where = card > 0 ? card + "번 카드 " + (slot == null ? "" : slot + " 칸") : slot == null ? "전체" : slot;
		return "[" + ruleLabel() + "] " + where.strip() + ": " + reason
				+ (text != null ? " — 문제 문장: \"" + text + "\"" : "")
				+ (suggestion != null ? " — 예: \"" + suggestion + "\"" : "");
	}
}
