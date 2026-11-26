package app.briefly.ad.domain.check;

import java.util.List;
import java.util.Locale;

/** 브랜드가 쓰지 않는 표현 검사. */
final class BrandForbiddenTerms implements ComplianceRule {

	private final List<String> terms;

	BrandForbiddenTerms(List<String> terms) {
		this.terms = terms == null ? List.of() : List.copyOf(terms);
	}

	@Override
	public void check(Checked checked, List<Problem> out) {
		String withoutNames = checked.withoutNames();
		for (String term : terms) {
			if (!term.isBlank() && withoutNames.contains(term.toLowerCase(Locale.ROOT))) {
				out.add(checked.issue("브랜드 금지 표현", "'" + term + "'은(는) 이 브랜드에서 쓰지 않는 표현입니다"));
			}
		}
	}
}
