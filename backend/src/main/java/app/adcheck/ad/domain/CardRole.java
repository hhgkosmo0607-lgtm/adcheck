package app.adcheck.ad.domain;

/** 카드의 역할. 틀은 역할의 순서로 정의된다. */
public enum CardRole {
	COVER("표지"),
	PHOTO("사진"),
	SCENE("생활 장면"),
	PROBLEM("고민"),
	PRODUCT("제품 등장"),
	BENEFIT("장점"),
	HOW_TO("사용법"),
	KNOWLEDGE("지식"),
	BRIDGE("제품 연결"),
	CRITERION("비교 기준"),
	COMPARE("같은 기준 대조"),
	SPEC("상세 정보"),
	QUOTE("후기 인용"),
	TERMS("혜택 조건"),
	CTA("구매 안내");

	private final String label;

	CardRole(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}

	/** 사실이 필요한 내용 카드. 표지·행동 권유·고민·사진은 장수 상한에서 뺀다. */
	public boolean needsContentFact() {
		return this != COVER && this != CTA && this != PROBLEM && this != PHOTO;
	}

	/** 원문 그대로 보존하는 후기·혜택 조건은 본문 말투를 고치지 않는다. */
	public boolean checksBodyStyle() { return this != QUOTE && this != TERMS; }

	/** 브랜드 이름은 광고의 처음과 끝에만 표시한다. */
	public boolean showsBrand() {
		return this == COVER || this == CTA;
	}

	/** 혼합형에서 글 양에 맞춰 사진 칸을 늘리는 역할. */
	public boolean adaptsPhotoPanel() {
		return this == BENEFIT;
	}

	/** 혼합형 특징 카드가 사진을 꽉 채우고 띠 위에 글을 쓰는 차례인지 (세 번째 특징부터: 룩북형 모양). ordinal은 같은 역할의 몇 번째(1부터) */
	public boolean bleedsAsFeature(int ordinal) {
		return this == BENEFIT && ordinal >= 3;
	}

	/** 마지막 제품 정보·가격 카드(구매 안내·혜택 조건). 사진을 어둡게 깔고 글을 얹어도 되는 유일한 카드다 */
	public boolean purchaseInfo() {
		return this == CTA || this == TERMS;
	}

	/** 광고의 처음과 끝(표지·구매 안내). 배치 변형 없이 고정하고, 사진이 없어도 늘 진한 브랜드 색에 로고를 둔다 */
	public boolean fixedLayout() {
		return this == COVER || this == CTA;
	}

	/** 제품 이름·가격·판매 링크를 채우는 카드 (구매 안내). AI 디자인도 제품 이름·가격을 꼭 넣는다 */
	public boolean carriesProduct() {
		return this == CTA;
	}

	/** 남은 사진을 채워 넣어도 되는 카드. 구매 안내는 제품 정보가 주인공이라 뺀다 */
	public boolean takesSparePhotos() {
		return !carriesProduct();
	}

	/** 번호(01, 02 ...)가 뜻이 있는 카드: 같은 역할이 여러 장인 장점·지식 카드. 표지·구매 안내에 "01"을 붙이지 않게 */
	public boolean numbered() {
		return this == BENEFIT || this == KNOWLEDGE;
	}

	/** 사진을 꽉 채우고 띠 위에 글을 쓰는 카드 (표지·생활 장면) */
	public boolean bleedsPhoto() {
		return this == COVER || this == SCENE;
	}

	/** 제품 위치를 알면 한쪽에 제품, 옆 빈 곳에 짧은 글을 쓰는 카드 (특징 소개: 제품 등장·장점). 사용법·지식처럼 글이 긴 카드는 나눈다 */
	public boolean besideProduct() {
		return this == PRODUCT || this == BENEFIT;
	}

	/** 사진 역할을 지키는 틀에서 사용 장면 사진만 쓰는 카드 (생활 장면) */
	public boolean scenePhotoOnly() {
		return this == SCENE;
	}

	/** 맞는 종류의 사진이 없으면 제품 사진으로 대신하는 카드 (후기 인용) */
	public boolean fallsBackToProductPhoto() {
		return this == QUOTE;
	}
}
