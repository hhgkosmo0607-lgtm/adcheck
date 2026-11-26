package app.briefly.ad.domain;

/** 업로드 사진 종류. 카드 틀이 카드마다 필요한 종류를 지정한다. */
public enum PhotoKind {
	PRODUCT("제품 단독"),
	SCENE("사용 장면"),
	DETAIL("디테일");

	private final String label;

	PhotoKind(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
