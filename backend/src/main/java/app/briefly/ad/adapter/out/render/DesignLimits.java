package app.briefly.ad.adapter.out.render;

/** AI 디자인 검사에 쓰는 크기·여백·색 대비 기준. */
final class DesignLimits {
	/** 글자 최소 크기(px)와 카드 가장자리 여백. 폰 화면(약 390pt 폭)에서 읽히는 크기 */
	static final int MIN_TITLE = 44, MIN_TEXT = 34, MIN_FILL = 20, SAFE_MARGIN = 24;
	/** 글자와 바탕의 최소 색 대비 (WCAG 큰 글자 기준 3:1). 사진 위의 글은 보지 않는다 */
	static final double MIN_CONTRAST = 3.0;
	/** 사진 카드에서 사진이 차지해야 하는 최소 넓이 (카드 대비) */
	static final double MIN_PHOTO_AREA = 0.6;
}
