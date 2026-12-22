package app.adcheck.ad.domain.check;

import java.util.List;

import app.adcheck.shared.domain.wording.FoodClaims;

/** 일반 식품은 근거 번호를 달아도 건강기능식품·의약품으로 오인하게 하는 표현을 쓸 수 없다. */
final class FoodRules implements ComplianceRule {
	@Override
	public void check(Checked checked, List<Problem> out) {
		for (String term : FoodClaims.in(checked.text()))
			out.add(checked.issue("식품 기능성·의약품 오인 표현", FoodClaims.message(term)));
	}
}
