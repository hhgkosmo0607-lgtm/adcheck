package app.briefly.shared.domain;

/** 광고 옵션: 사진 카드에서 글을 어디에 둘지. */
public enum TextLayout {
	/** 카드마다 알아서 */
	AUTO,
	/** 사진을 꽉 채우고 글을 사진 위에 */
	OVERLAY,
	/** 사진 칸과 글 칸을 나눈다 (글이 사진을 가리지 않게) */
	SEPARATE
}
