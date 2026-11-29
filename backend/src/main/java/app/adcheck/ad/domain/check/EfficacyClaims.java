package app.adcheck.ad.domain.check;

import java.util.List;
import java.util.Locale;

import app.adcheck.ad.domain.context.AdFact;

/** 사실 목록을 넘어선 효능 주장 검사. */
final class EfficacyClaims implements ComplianceRule {
	/**
	 * 효능·안전성 주장. 사실 목록(근거 있는 사실)에 같은 말이 있을 때만 쓸 수 있다.
	 * AI가 "물세탁 가능"을 "위생적"으로, "면 100%"를 "피부에 안전한"으로 넓혀 쓰는 것을 막는다.
	 */
	static final List<String> EFFICACY = List.of(
			"위생", "항균", "살균", "멸균", "무독성", "무해", "친환경", "저자극", "유기농", "오가닉", "안전한");

	@Override
	public void check(Checked checked, List<Problem> out) {
		String withoutNames = checked.withoutNames();
		List<AdFact> allowedBy = checked.allowedBy();
		for (String term : EFFICACY) {
			if (withoutNames.contains(term) && allowedBy.stream().noneMatch(f -> f.content().toLowerCase(Locale.ROOT).contains(term))) {
				out.add(checked.issue("근거 없는 효능",
						"'" + term + "'은(는) 사실 목록에 그 내용이 있을 때만 쓸 수 있습니다. 사실에 적힌 그대로 쓰세요"));
			}
		}
	}
}
