package app.adcheck.page.domain;

/** 제작이 지금 어디까지 왔는지. 화면에는 label을 보여 준다. */
public enum PageStage {
	WRITE("글을 쓰고 있어요"),
	LOCK("사실과 맞는지 확인하고 있어요"),
	REVIEW("뜻이 사실과 같은지 검수하고 있어요"),
	RENDER("상세페이지 이미지를 그리고 있어요");

	private final String label;

	PageStage(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
