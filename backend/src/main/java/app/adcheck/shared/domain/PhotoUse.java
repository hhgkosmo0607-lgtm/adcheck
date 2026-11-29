package app.adcheck.shared.domain;

/** 광고 옵션: 올린 사진을 어떻게 쓸지. */
public enum PhotoUse {
	/** AI가 카드마다 어울리는 사진을 고른다 (흐리거나 제품이 안 보이는 사진은 뺀다) */
	AUTO,
	/** 올린 사진을 전부 쓴다. 사진이 카드보다 많으면 장수를 최대 10장까지 늘린다 */
	ALL
}
