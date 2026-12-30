package app.adcheck.shared.domain.ai;

/** 모델 설정표의 단계. */
public enum Stage {
	BRIEF, PLAN, COPY, REVIEW,
	/** 사진 고르기: 올린 사진을 보고 카드마다 어울리는 사진을 고른다 (이미지 인식) */
	PHOTO,
	/** 사진 종류 붙이기: 사진을 올릴 때 한 장을 보고 PRODUCT·DETAIL·SCENE 중 하나를 붙인다 (이미지 인식, 한 단어 답) */
	PHOTO_KIND,
	/** 장점 찾기 (간편 모드): 판매 페이지 글과 제품 사진에서 장점 후보를 뽑는다 */
	FACTS,
    /** 광고 생성의 참고 재료 추출 비용. 모델 선택은 FACTS를 재사용한다. */
    MATERIALS,
	/** 판매 페이지에서 후기 원문 후보 찾기 */
	REVIEWS,
    /** 판매 페이지 상세 정보 후보 */
    SPECS,
	/** 카드 디자인: 카드마다 HTML·CSS를 짠다. 글자는 비워 두고 렌더러가 검수 통과한 문장을 그대로 채운다 */
	DESIGN;

	/**
	 * 답이 짧고 정해진 모양이라 가벼운 모델로도 충분한 단계 (요청 해석·사진 종류·상세 후보·후기 원문 찾기).
	 * Gemini 무료 키에서 주 모델 한도를 글·디자인 단계에 남기려고 가벼운 모델을 먼저 부른다
	 */
	/** 고객이 읽는 글을 짜고 쓰는 단계 (기획·문구). 가장 좋은 글 모델에 맡긴다 (docs/ai-routing.md 2장) */
	public boolean writing() {
		return this == PLAN || this == COPY;
	}

	public boolean light() {
		return this == BRIEF || this == PHOTO_KIND || this == SPECS || this == REVIEWS;
	}

	/**
	 * 양이 많고 모양이 정해진 단계 (코드 짜기·뽑기·요청 해석).
	 * 단계별 경로에서 한 제공자의 지출이 한도에 가까워지면 이 단계부터 싼 경로로 돌린다 (docs/ai-routing.md)
	 */
	public boolean bulk() {
		return this == DESIGN || extraction() || this == SPECS || this == REVIEWS || this == BRIEF;
	}

	/**
	 * 판매 페이지 글·사진에서 사실 후보를 뽑는 단계.
	 * 뽑은 뒤 인용을 원문과 대조하므로, 사진 없이 글만 있으면 싼 경로로 먼저 보낸다
	 */
	public boolean extraction() {
		return this == FACTS || this == MATERIALS;
	}

	/** 사진을 보내는 단계 (사진 고르기·사진 종류·사진이 있을 때의 사실 뽑기). 사진을 받는 제공자가 있어야 한다 */
	public boolean seesPhotos() {
		return this == PHOTO || this == PHOTO_KIND || this == FACTS;
	}

	/** 실제로 AI를 부르는 단계인지. MATERIALS는 비용 기록에만 쓰는 이름이고 호출은 FACTS 경로로 간다 */
	public boolean called() {
		return this != MATERIALS;
	}

	/** AI가 실패하면 AI 없이 기본 틀로 넘어가는 단계 (카드 디자인 → card.css). 부를 곳이 없어도 서비스는 돈다 */
	public boolean fallsBackWithoutAi() {
		return this == DESIGN;
	}
}
