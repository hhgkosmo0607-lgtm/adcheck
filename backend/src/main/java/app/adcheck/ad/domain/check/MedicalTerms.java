package app.adcheck.ad.domain.check;

import java.util.List;

import app.adcheck.shared.domain.wording.MedicalWords;

/** 질병 예방·치료 표현 검사. */
final class MedicalTerms implements ComplianceRule {
	private final String itemName;

	MedicalTerms(String itemName) {
		this.itemName = itemName;
	}

	@Override
	public void check(Checked checked, List<Problem> out) {
		String lower = checked.lower();
		for (String term : MedicalWords.WORDS) {
			if (lower.contains(term)) {
				out.add(checked.issue("질병 예방·치료 표현", itemName + " 광고에는 '" + term + "' 같은 의학적 표현을 쓸 수 없습니다"));
			}
		}
	}
}
