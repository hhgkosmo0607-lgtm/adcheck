package app.adcheck.page.domain;

import java.util.Locale;

/**
 * 구역 종류. 블로그는 INTRO·BODY·CLOSING, 상세페이지는 HERO·FEATURE·SPECS·HOWTO·PURCHASE에
 * 업종별 구역(의류 FIT·SIZE·CARE, 화장품 INGREDIENTS·INGREDIENT_LIST, 식품 RAW_MATERIALS·NUTRITION)이 더해진다.
 * 블로그는 적힌 순서가 글에 놓이는 순서다. 상세페이지의 구역과 순서는 업종({@link PageCategory})이 정한다.
 */
public enum SectionKind {
	INTRO("도입", false, false),
	BODY("본문", false, false),
	CLOSING("맺음", false, false),
	HERO("첫 화면", true, false),
	FEATURE("특징", true, false),
	SPECS("상세 정보", true, true),
	HOWTO("사용법", true, false),
	PURCHASE("구매 안내", true, true),
	/** 의류: 핏·소재 (AI가 사실로 쓴다) */
	FIT("핏·소재", true, false),
	/** 의류: 사이즈 표 (상세 정보 중 치수 줄을 코드가 옮긴다) */
	SIZE("사이즈", true, true),
	/** 의류: 세탁·관리 (AI가 사실로 쓴다) */
	CARE("세탁·관리", true, false),
	/** 화장품: 핵심 성분 (AI가 사실로 쓴다) */
	INGREDIENTS("핵심 성분", true, false),
	/** 화장품: 전성분 (사실 목록의 "전성분" 사실을 코드가 그대로 옮긴다) */
	INGREDIENT_LIST("전성분", true, true),
	RAW_MATERIALS("원재료", true, true),
	NUTRITION("영양정보", true, true);

	private final String label;
	private final boolean forDetail;
	private final boolean filledByCode;

	SectionKind(String label, boolean forDetail, boolean filledByCode) {
		this.label = label;
		this.forDetail = forDetail;
		this.filledByCode = filledByCode;
	}

	/** 화면에 보이는 구역 이름. 코드가 채우는 구역은 이 이름이 구역 제목이 된다. 화면은 API로 받은 이 값을 쓴다 */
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

	/** 사실이나 상세 정보에서 옮긴 글을 검수 때 원본과 대조하는 구역 */
	boolean copiesFacts() {
		return this == INGREDIENT_LIST || this == RAW_MATERIALS || this == NUTRITION;
	}

	/** 식품의 확정 사실과 상세 정보 항목에 쓰는 머리말 */
	boolean matchesFoodLabel(String text) {
		return switch (this) {
			case RAW_MATERIALS -> text.startsWith("원재료");
			case NUTRITION -> text.startsWith("영양정보") || text.startsWith("영양성분");
			default -> false;
		};
	}

	/** 사진을 붙이는 구역인지. 블로그는 모든 구역에, 상세는 대표·특징 등에 차례로 붙인다 */
	public boolean takesPhoto() {
		return !filledByCode && this != HOWTO && this != CARE;
	}

	/** 도입과 상세페이지에는 분위기 사진을 붙이지 않는다. */
	public boolean allowsStock() {
		return this == BODY || this == CLOSING;
	}

	/** 글 맨 위에서 제목과 함께 놓이는 구역인지 (대표) */
	public boolean opensPage() {
		return this == HERO;
	}

	/** 일반 구성으로 읽는다 */
	public static SectionKind read(String name, PageKind page) {
		return read(name, page, null);
	}

	/** AI가 쓴 이름을 읽는다. 모르는 이름과 이 업종 구성에 없는 구역은 그 종류의 가운데 구역으로 본다 */
	public static SectionKind read(String name, PageKind page, PageCategory category) {
		try {
			SectionKind kind = valueOf(String.valueOf(name).strip().toUpperCase(Locale.ROOT));
			if (PageCategory.orGeneral(category).allows(page, kind)) return kind;
		} catch (IllegalArgumentException e) {
			// 아래 기본값
		}
		return page.rendered() ? FEATURE : BODY;
	}
}
