package app.briefly.ad.domain.check;

/**
 * 고치기 횟수를 다 쓴 뒤에도 남은 문제를 실패 대신 어떻게 정리할지. 문제 종류별 정책은 {@link CopyRule}이 고르고 {@link #of}로 조회한다.
 * 정리할 수 없을 때 사용자에게 보일 쉬운 말도 정책이 가진다.
 */
public enum Fallback {
	/** 글을 칸 길이에 맞게 자른다 (글자 수·캡션 길이·해시태그 수) */
	TRIM,
	/** 빈 칸을 안전한 기본 문구로 채운다 */
	DEFAULT_TEXT,
	/** 규격에 없는 칸을 지운다 */
	REMOVE_SLOT,
	/** 목록에 없거나 근거 없거나 다른 제품의 사실 번호를 지운다. 장점 문장이면 근거 있는 사실 문장으로 바꾼다 */
	CLEAN_FACTS,
	/** 근거 없는 장점 문장을 근거 있는 사실 문장으로 바꾼다 */
	FACT_TEXT,
	/** 핵심 사실을 쓰는 카드가 없으면 장점 카드 하나를 핵심 사실 문장으로 바꾼다 */
	KEY_FACT,
	/** 카드 역할을 규격대로 맞춘다 */
	FIX_ROLE,
	/** 혼합형 특징 카드는 빼고 장수를 줄인다. 뺄 수 없으면 정해 둔 사실 문장으로 바꾼다 */
	FEATURE_CARD,
	/** 꼭 표시할 글(후기 원문·혜택 조건·비교 사실)을 넣는다 */
	ADD_REQUIRED,
	/** 법규 검수에 걸린 문장을 빼거나 안전한 문장으로 바꾸고 "확인이 필요한 곳"으로 남긴다 */
	REMOVE_EXPRESSION,
	/** 코드로 고칠 수 없다. 쉬운 말로 실패한다 */
	GIVE_UP_LAYOUT,
	/** AI 답을 끝내 읽지 못했다 */
	GIVE_UP_ANSWER;

	/** 고칠 수 없을 때 사용자에게 보일 말 */
	static final String TOO_FEW_FACTS = "광고에 쓸 제품 특징이 모자라요. 제품 정보에 근거가 있는 특징을 하나 더 적어 주세요";
	static final String GENERIC = "광고 문구를 끝까지 다듬지 못했어요. 잠시 뒤 다시 만들거나 요청 내용을 조금 바꿔 주세요";

	public static Fallback of(Problem p) {
		return p.rule().fallback(p);
	}

	/** 이 정책으로도 고치지 못했을 때 사용자에게 보일 말 */
	public String failure() {
		return switch (this) {
			case GIVE_UP_LAYOUT -> "AI가 카드 구성을 끝까지 맞추지 못했어요. 잠시 뒤 다시 만들어 주세요";
			case GIVE_UP_ANSWER -> "AI 답을 읽지 못했어요. 잠시 뒤 다시 만들어 주세요";
			case FACT_TEXT, KEY_FACT, FEATURE_CARD, CLEAN_FACTS -> TOO_FEW_FACTS;
			default -> GENERIC;
		};
	}
}
