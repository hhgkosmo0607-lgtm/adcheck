package app.briefly.ad.domain.check;

import java.util.List;

/** 질병 예방·치료 표현 검사. */
final class MedicalTerms implements ComplianceRule {
	/** 질병 예방·치료를 암시하는 표현. 일반 품목은 어떤 경우에도 쓸 수 없다. */
	static final List<String> MEDICAL = List.of(
			"치료", "완치", "치유", "질병", "질환", "염증", "처방", "의약", "약효", "특효", "면역력", "항암",
			"혈압", "혈당", "당뇨", "아토피", "부작용 없", "부작용없", "부작용 제로");

	private final String itemName;

	MedicalTerms(String itemName) {
		this.itemName = itemName;
	}

	@Override
	public void check(Checked checked, List<Problem> out) {
		String lower = checked.lower();
		for (String term : MEDICAL) {
			if (lower.contains(term)) {
				out.add(checked.issue("질병 예방·치료 표현", itemName + " 광고에는 '" + term + "' 같은 의학적 표현을 쓸 수 없습니다"));
			}
		}
	}
}
