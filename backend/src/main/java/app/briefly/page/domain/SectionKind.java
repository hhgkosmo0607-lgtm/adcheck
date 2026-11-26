package app.briefly.page.domain;

import java.util.Locale;

/**
 * 구역 종류. 블로그는 INTRO·BODY·CLOSING, 상세페이지는 HERO·FEATURE·SPECS·HOWTO·PURCHASE.
 * 적힌 순서가 글에 놓이는 순서다.
 */
public enum SectionKind {
	INTRO("도입", false, false),
	BODY("본문", false, false),
	CLOSING("마무리", false, false),
	HERO("대표", true, false),
	FEATURE("특징", true, false),
	SPECS("상세 정보", true, true),
	HOWTO("사용법", true, false),
	PURCHASE("구매 안내", true, true);

	private final String label;
	private final boolean forDetail;
	private final boolean filledByCode;

	SectionKind(String label, boolean forDetail, boolean filledByCode) {
		this.label = label;
		this.forDetail = forDetail;
		this.filledByCode = filledByCode;
	}

	public String label() {
		return label;
	}

	public boolean forDetail() {
		return forDetail;
	}

	/** AI가 쓰지 않고 제품 정보로 코드가 채우는 구역 (상세 정보·구매 안내) */
	public boolean filledByCode() {
		return filledByCode;
	}

	/** 사진을 붙이는 구역인지. 대표 구역이 첫 사진을, 특징 구역이 남은 사진을 차례로 받는다 */
	public boolean takesPhoto() {
		return forDetail && !filledByCode && this != HOWTO;
	}

	/** 글 맨 위에서 제목과 함께 놓이는 구역인지 (대표) */
	public boolean opensPage() {
		return this == HERO;
	}

	/** AI가 쓴 이름을 읽는다. 모르는 이름은 그 종류의 가운데 구역으로 본다 */
	public static SectionKind read(String name, PageKind page) {
		try {
			SectionKind kind = valueOf(String.valueOf(name).strip().toUpperCase(Locale.ROOT));
			if (page.allows(kind)) return kind;
		} catch (IllegalArgumentException e) {
			// 아래 기본값
		}
		return page.rendered() ? FEATURE : BODY;
	}
}
