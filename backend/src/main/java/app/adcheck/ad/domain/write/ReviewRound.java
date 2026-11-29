package app.adcheck.ad.domain.write;

import java.util.List;

import app.adcheck.ad.domain.check.Problem;

/** 법규 검수 한 번의 결과. 걸린 문장은 카피 단계로 돌려보낸다. */
public record ReviewRound(int round, boolean passed, List<Problem> issues) {
	public ReviewRound {
		issues = issues == null ? null : List.copyOf(issues);
	}

}
