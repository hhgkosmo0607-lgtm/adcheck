package app.adcheck.ad.domain;

import java.util.Locale;

import app.adcheck.shared.domain.ProductLine;

/**
 * 광고 장르. 장르마다 바이럴이 되는 방식이 달라서, 카드 구성(템플릿)·카피 지시문·시각 스타일을 묶어서 고른다.
 *
 * @param line      이 장르 제품의 업종. 상세페이지 구성(page의 PageCategory)을 처음 고를 때 쓴다
 * @param available false면 화면에 "준비 중"으로만 보이고 만들 수 없다 (이유는 notReady에 적는다)
 */
public enum Genre {
	FASHION("의류·패션", "룩·핏·소재와 착용 장면, 있으면 후기·혜택까지", TemplateType.MIXED, ProductLine.CLOTHING, true, null),
	GOODS("생활용품·잡화", "제품 특징과 생활 장면, 있으면 후기·혜택까지", TemplateType.MIXED, ProductLine.GENERAL, true, null),
	APP("프로그램·앱·서비스", "문제 → 해결 화면 → 기능 3가지 → 체험", TemplateType.APP_SHOWCASE, ProductLine.GENERAL, true, null),
	BEAUTY("화장품", "제품 특징과 사용 장면, 후기·혜택 (화장품법 표현 검수)", TemplateType.MIXED, ProductLine.COSMETICS, true, null),
	FOOD("식품", "맛·식감과 먹는 장면, 원재료·보관 방법 (일반 식품 표현 검수)", TemplateType.MIXED, ProductLine.FOOD, true, null),
	MUSIC("음악", "신곡 공개 · 분위기 · 들을 곳", TemplateType.INFO, ProductLine.GENERAL, false, "음악은 제품·가격이 없는 구성이라 카드 틀을 새로 만드는 중이에요"),
	PERSON("사람·퍼스널 브랜딩", "소개 → 이야기 → 하는 일 → 연락", TemplateType.INFO, ProductLine.GENERAL, false,
			"사람 소개는 초상·경력 표현 검수 기준을 정하는 중이에요");

	public static final Genre DEFAULT = GOODS;

	public static Genre orDefault(Genre value) {
		return value == null ? DEFAULT : value;
	}

	private final String label;
	private final String hint;
	private final TemplateType template;
	private final ProductLine line;
	private final boolean available;
	private final String notReady;

	Genre(String label, String hint, TemplateType template, ProductLine line, boolean available, String notReady) {
		this.label = label;
		this.hint = hint;
		this.template = template;
		this.line = line;
		this.available = available;
		this.notReady = notReady;
	}

	/**
	 * 제품에 저장된 장르 이름(products.genre)을 읽는다. 없거나 모르는 이름이면 기본 장르.
	 * 저장 값은 상수 이름이지만 예전 값에 대비해 앞뒤 빈칸과 대소문자를 가리지 않는다.
	 */
	public static Genre stored(String name) {
		if (name == null) return DEFAULT;
		try {
			return valueOf(name.strip().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			return DEFAULT;
		}
	}

	public String label() {
		return label;
	}

	public String hint() {
		return hint;
	}

	/** 이 장르의 기본 카드 틀 */
	public TemplateType template() {
		return template;
	}

    /** 여러 제품·예전 예시 요청은 기존 장르 틀을 유지한다. 혼합형은 제품 하나 전용이다. */
    public TemplateType templateFor(AdSubject subject, boolean creativeChoice) {
        if (template.fixedCardFlow() && (creativeChoice || subject != null && !subject.singleProduct()))
            return this == FASHION ? TemplateType.FASHION_LOOK : TemplateType.PRODUCT_INTRO;
        return template;
    }

	/** 이 장르 제품의 업종 (상세페이지 구성을 처음 고를 때) */
	public ProductLine productLine() {
		return line;
	}

	public boolean available() {
		return available;
	}

	public String notReady() {
		return notReady;
	}

	/** 앱은 기존 화면 캡처 구성을 쓴다. */
	public boolean allowsCreativeChoice() { return this != APP; }

	/** 화면 캡처는 원본 배경을 유지한다. */
	public boolean allowsCutout() { return this != APP; }

	public boolean screenCapture() { return this == APP; }

	/** 카피 지시문 파일 이름 (prompts/v1/genre-{name}.md) */
	public String guideName() {
		return "genre-" + name().toLowerCase();
	}
}
