package app.adcheck.ad.domain.check;

import java.util.List;

/** 한 칸의 법규 문제를 순서대로 더하는 규칙. */
interface ComplianceRule {
	void check(Checked text, List<Problem> out);
}
