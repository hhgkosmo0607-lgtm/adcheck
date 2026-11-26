package app.briefly.ad.domain.check;

import java.util.List;
import java.util.Locale;

import app.briefly.ad.domain.context.AdFact;

/** 근거와 맥락이 필요한 최상급·절대 표현 검사. */
final class Superlatives implements ComplianceRule {
	/** 최상급·절대 표현. 사실 목록(근거 있는 사실)에 같은 표현이 있을 때만 쓸 수 있다. */
	static final List<String> SUPERLATIVES = List.of(
			"최고", "최상", "최초", "최강", "1위", "일등", "넘버원", "no.1", "no1", "유일", "완벽", "100%",
			"무조건", "보장", "영구", "평생", "기적");

	@Override
	public void check(Checked checked, List<Problem> out) {
		String lower = checked.lower();
		List<AdFact> allowedBy = checked.allowedBy();
		for (String term : SUPERLATIVES) {
			if (lower.contains(term) && allowedBy.stream().noneMatch(f -> backedBy(f, term, lower))) {
				out.add(checked.issue("최상급·절대 표현", "'" + term + "'은(는) 사실 목록에 근거가 있을 때만 쓸 수 있습니다"));
			}
		}
	}

	/**
	 * 근거 있는 사실에 같은 표현이 있고, 문장도 그 사실과 같은 맥락으로 썼는지.
	 * 맥락 = 사실에서 그 표현 바로 앞 단어. 사실 "린넨 100%"는 "린넨 100% 앞치마"를 허용하지만 "만족도 100%"는 허용하지 않는다.
	 */
	static boolean backedBy(AdFact f, String term, String lowerText) {
		if (!f.hasEvidence()) return false;
		String content = f.content().toLowerCase(Locale.ROOT);
		int at = content.indexOf(term);
		if (at < 0) return false;
		String before = content.substring(0, at).strip();
		if (before.isEmpty()) return true;
		String[] words = before.split("\\s+");
		return lowerText.contains(words[words.length - 1]);
	}
}
