package app.adcheck.account.domain;

/** 요금제. 달마다 만들 수 있는 결과물 수는 설정(adcheck.credits.monthly)에서 정한다. */
public enum Plan {
	FREE,
	PAID;

	/** 요금제를 정하지 않은 사용자 */
	public static Plan basic() {
		return FREE;
	}
}
