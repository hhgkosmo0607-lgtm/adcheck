package app.briefly.ad.domain.check;

/** 자동 검사 이름과 끝내 고치지 못했을 때의 처리. 화면 글자는 label로만 쓴다. */
public enum CopyRule {
	LENGTH("글자 수", Fallback.TRIM),
	CAPTION_LENGTH("캡션 길이", Fallback.TRIM),
	HASHTAG_COUNT("해시태그 수", Fallback.TRIM),
	EMPTY_SLOT("빈 칸", Fallback.DEFAULT_TEXT),
	CAPTION("캡션", Fallback.DEFAULT_TEXT),
	UNKNOWN_SLOT("없는 칸", Fallback.REMOVE_SLOT),
	UNKNOWN_FACT("없는 사실 번호", Fallback.CLEAN_FACTS),
	UNSUPPORTED_FACT("근거 없는 사실", Fallback.CLEAN_FACTS),
	PRODUCT_OWNER("제품 구분", Fallback.CLEAN_FACTS),
	GENERAL_KNOWLEDGE("일반 지식", Fallback.CLEAN_FACTS),
	FACT_REFERENCE("근거 번호", Fallback.FACT_TEXT),
	KEY_MESSAGE("핵심 메시지", Fallback.KEY_FACT),
	CARD_ROLE("카드 역할", Fallback.FIX_ROLE),
	FEATURE_FACT("특징 사실", Fallback.FEATURE_CARD),
	FEATURE_REPEAT("특징 반복", Fallback.FEATURE_CARD),
	REQUIRED_MATERIAL("광고 자료 필수 표시", Fallback.GIVE_UP_LAYOUT),
	MISSING_COMPARISON("비교 특징 누락", Fallback.GIVE_UP_LAYOUT),
	JSON_FORMAT("JSON 형식", Fallback.GIVE_UP_ANSWER),
	CARD_COUNT("카드 수", Fallback.GIVE_UP_LAYOUT),
	REQUIRED_CARD("필수 카드", Fallback.GIVE_UP_LAYOUT),
	COMPARISON_CARD("비교 카드", Fallback.GIVE_UP_LAYOUT),
	NAME_REPEAT("이름 반복", Fallback.FACT_TEXT, true),
	PRICE_REPEAT("가격 중복", Fallback.FACT_TEXT, true),
	PURCHASE_TITLE("구매 안내 제목", Fallback.FACT_TEXT, true),
	PURCHASE_ACTION("구매 행동", Fallback.FACT_TEXT, true),
	PREVIOUS_REPEAT("앞 카드 반복", Fallback.FACT_TEXT, true),
	CAPTION_REPEAT("캡션 반복", Fallback.FACT_TEXT, true),
	TITLE_REPEAT("제목 반복", Fallback.FACT_TEXT, true),
	COVER_REPEAT("표지 반복", Fallback.FACT_TEXT, true),
	PHOTO_DESCRIPTION("사진 묘사", Fallback.FACT_TEXT, true),
	MIXED_REGISTER("말투 혼용", Fallback.FACT_TEXT, true),
	AI_STYLE("AI 티", Fallback.FACT_TEXT, true),
	LEGACY("이전 규칙", Fallback.FACT_TEXT, true),
	COMPLIANCE("법규 검수", Fallback.REMOVE_EXPRESSION);

	private final String label;
	private final Fallback fallback;
	private final boolean needsSlot;

	CopyRule(String label, Fallback fallback) { this(label, fallback, false); }

	CopyRule(String label, Fallback fallback, boolean needsSlot) {
		this.label = label;
		this.fallback = fallback;
		this.needsSlot = needsSlot;
	}

	public String label() { return label; }

	/** 저장된 형식 검사 이름을 읽을 때만 쓴다. 새 검사는 enum으로 만든다. */
	public static CopyRule fromLabel(String label) {
		for (CopyRule rule : values()) if (rule != COMPLIANCE && rule != LEGACY && rule.label.equals(label)) return rule;
		return LEGACY;
	}

	public Fallback fallback(Problem problem) {
		if (this == REQUIRED_MATERIAL) return problem.suggestion() != null && (problem.card() > 0 || "caption".equals(problem.slot()))
				? Fallback.ADD_REQUIRED : Fallback.GIVE_UP_LAYOUT;
		if (this == MISSING_COMPARISON) return problem.suggestion() != null && problem.card() > 0
				? Fallback.FACT_TEXT : Fallback.GIVE_UP_LAYOUT;
		return !needsSlot || problem.card() > 0 && problem.slot() != null ? fallback : Fallback.GIVE_UP_LAYOUT;
	}
}
