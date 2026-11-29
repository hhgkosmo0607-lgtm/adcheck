package app.adcheck.ad.domain;

/** 제작 중일 때 화면에 보여줄 세부 단계. */
public enum JobStage {
	PLAN("기획"),
	COPY("카피"),
	REVIEW("법규 검수"),
	PHOTO("사진 고르기"),
	/** AI가 카드 디자인(HTML·CSS)을 짜는 중. AI 디자인을 끄면 건너뛴다 */
	DESIGN("디자인"),
	RENDER("렌더링"),
	PUBLISH("게시");

	private final String label;

	JobStage(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
