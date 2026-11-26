package app.briefly.ad.domain;

/**
 * 광고 장르. 장르마다 바이럴이 되는 방식이 달라서, 카드 구성(템플릿)·카피 지시문·시각 스타일을 묶어서 고른다.
 *
 * @param available false면 화면에 "준비 중"으로만 보이고 만들 수 없다 (이유는 notReady에 적는다)
 */
public enum Genre {
	FASHION("의류·패션", "룩·핏·소재와 착용 장면, 있으면 후기·혜택까지", TemplateType.MIXED, true, null),
	GOODS("생활용품·잡화", "제품 특징과 생활 장면, 있으면 후기·혜택까지", TemplateType.MIXED, true, null),
	APP("프로그램·앱·서비스", "문제 → 해결 화면 → 기능 3가지 → 체험", TemplateType.APP_SHOWCASE, true, null),
	BEAUTY("화장품", "제품 특징과 사용 장면, 후기·혜택 (화장품법 표현 검수)", TemplateType.MIXED, true, null),
	MUSIC("음악", "신곡 공개 · 분위기 · 들을 곳", TemplateType.INFO, false, "음악은 제품·가격이 없는 구성이라 카드 틀을 새로 만드는 중이에요"),
	PERSON("사람·퍼스널 브랜딩", "소개 → 이야기 → 하는 일 → 연락", TemplateType.INFO, false,
			"사람 소개는 초상·경력 표현 검수 기준을 정하는 중이에요");

	public static final Genre DEFAULT = GOODS;

	public static Genre orDefault(Genre value) {
		return value == null ? DEFAULT : value;
	}

	private final String label;
	private final String hint;
	private final TemplateType template;
	private final boolean available;
	private final String notReady;

	Genre(String label, String hint, TemplateType template, boolean available, String notReady) {
		this.label = label;
		this.hint = hint;
		this.template = template;
		this.available = available;
		this.notReady = notReady;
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
