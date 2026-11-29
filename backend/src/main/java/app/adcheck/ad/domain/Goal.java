package app.adcheck.ad.domain;

/** 광고 목적. 틀리면 기획 전체가 틀어지므로 추론해도 반드시 확인받는다. */
public enum Goal {
	AWARENESS("인지"),
	INTEREST("관심"),
	PURCHASE("구매"),
	EVENT("이벤트");

	private final String label;

	Goal(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
