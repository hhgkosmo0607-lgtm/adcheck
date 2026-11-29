package app.adcheck.page.domain;

/** 만들 글의 종류. 상세페이지만 이미지로 그린다. */
public enum PageKind {
	BLOG("블로그 글", false),
	DETAIL("상세페이지", true);

	private final String label;
	private final boolean rendered;

	PageKind(String label, boolean rendered) {
		this.label = label;
		this.rendered = rendered;
	}

	public String label() {
		return label;
	}

	/** 구역을 이미지로 그려 저장하는 종류인지 */
	public boolean rendered() {
		return rendered;
	}

	/** 이 종류의 글에 들어갈 수 있는 구역인지 */
	public boolean allows(SectionKind section) {
		return section.forDetail() == rendered;
	}
}
