package app.briefly.ad.domain.render;

import app.briefly.ad.domain.CardRole;

/**
 * 기본 틀 카드에서 사진과 글을 놓는 방법. 배치마다 제품을 둘 자리와 사진 위 글 자리(카드 비율, {@link LayoutSpec}의 띠·옆 상자)를 가진다.
 * 어느 배치를 쓸지는 {@link PlacementPolicy}, 사진을 칸에 넣는 계산은 {@link PhotoFit}이 맡고, HTML·CSS는 이 값을 클래스로 옮길 뿐이다.
 * 기본은 사진 칸과 글 칸을 나눠 겹치지 않게 한다. 사진을 꽉 채우고 글을 겹치는 것은 표지·생활 장면(의도된 띠 위에 글),
 * 제품 위치를 알아 글 자리가 제품을 비켜 가는 카드, 룩북형 사진 카드(색 띠·상자 없이 사진 위에 바로), 사용자가 '사진 위'를 고른 경우뿐이다.
 * <p>
 * 배치 모양은 인스타 광고 315개 분석의 디자인 안(docs/design/ad-templates/layout-analysis.md)을 따른다:
 * 사진·글 분리({@link #TOP}), 아래 짧은 설명({@link #FULL}), 위 제목·아래 제품({@link #FULL_TOP}),
 * 한쪽 제품·옆 짧은 글({@link #BESIDE_RIGHT}·{@link #BESIDE_LEFT}).
 */
public enum PhotoPlacement {
	/** 사진 없음: 글만 가운데 */
	NONE(0.5, 0.5, null),
	/** 아래 짧은 설명: 사진을 꽉 채우고 제품은 위쪽 60% 가운데, 글은 아래쪽 카드 색으로 진해지는 띠 위에 (글 [7,70,86,23]%) */
	FULL(0.5, 0.30, new Area(0, 1 - LayoutSpec.BAND, 1, 1)),
	/** 위 제목·아래 제품: FULL과 같고 띠와 글이 위쪽 (제품 [20,38,60,52]%, 글 [7,7,86,24]%). 제품이 사진 아래쪽에 있을 때 */
	FULL_TOP(0.5, 0.64, new Area(0, 0, 1, LayoutSpec.BAND)),
	/** 사진·글 분리: 위 사진 칸 + 아래 카드 색 글 칸. 글 칸은 글 양에 맞춰 카드 높이의 22~45%, 나머지는 사진 칸(가로로 넓은 사진은 확대하지 않는 높이까지만). 가로로 넓거나 보통 비율 사진. 제품은 가운데보다 조금 위(글 반대쪽) */
	TOP(0.5, 0.42, null),
	/** 왼쪽 사진 칸 + 오른쪽 글 칸 (줄바꿈된 글 폭에 맞춰 카드 너비의 30~50%). 세로로 긴 사진이나 세로로 긴 제품 (위아래로 나누면 제품이 잘린다). 제품은 조금 왼쪽·위 */
	SIDE(0.44, 0.45, null),
	/** 한쪽 제품·옆 짧은 글: 사진을 꽉 채우고 제품은 왼쪽(제품 [8,22,44,65]%), 글은 오른쪽 빈 곳의 카드 색 상자에 */
	BESIDE_RIGHT(0.30, 0.545, new Area(1 - LayoutSpec.BESIDE_SIDE, 0, 1, 1)),
	/** BESIDE_RIGHT의 좌우 반대: 제품은 오른쪽, 글 상자는 왼쪽 */
	BESIDE_LEFT(0.70, 0.545, new Area(0, 0, LayoutSpec.BESIDE_SIDE, 1)),
	/** 룩북형 사진 카드: 사진을 꽉 채우고 짧은 글을 아래쪽 사진 위에 바로 (색 띠·글 상자 없이 아주 옅은 그늘과 글자 그림자만). 제품은 위쪽 */
	CAPTION(0.5, 0.40, new Area(0, 0.70, 1, 1)),
	/** CAPTION의 위아래 반대: 제품이 사진 아래쪽에 있을 때 글은 위쪽 */
	CAPTION_TOP(0.5, 0.60, new Area(0, 0, 1, 0.30)),
	/** 사진 전체 위에 상자 없는 글과 가장자리 그늘: 사용자가 '사진 위'를 골랐을 때만 */
	OVERLAY(0.5, 0.5, null),
	/** 사진 전체에 그늘을 깔고 글: 구매 안내·혜택 조건만 ({@link CardRole#purchaseInfo()}). 글이 아래쪽이라 제품은 위쪽에 */
	SHADED(0.5, 0.30, null),
	/** 화면 캡처: 기기 틀에 통째로, 글은 아래 칸 */
	SCREEN(0.5, 0.5, null),
	/** 누끼 사진: 밝은 단색 위 사진 칸에 통째로, 글은 아래 칸 */
	CUTOUT(0.5, 0.5, null);

	/** 제품 가운데를 둘 자리 (사진 칸의 비율) */
	private final double aimX, aimY;
	/** 사진 위에 글이 놓이는 자리 (카드의 비율). 사진과 글이 겹치지 않거나 그때그때 다르면 null */
	private final Area text;

	PhotoPlacement(double aimX, double aimY, Area text) {
		this.aimX = aimX;
		this.aimY = aimY;
		this.text = text;
	}

	/** 카드 비율의 네모 [x0, y0]~[x1, y1] */
	record Area(double x0, double y0, double x1, double y1) {
	}

	double aimX() {
		return aimX;
	}

	double aimY() {
		return aimY;
	}

	/** 사진 위 글 자리. 없으면 null */
	Area text() {
		return text;
	}

	/** 제품 쪽으로 옮겨 자르는 배치. 화면 캡처·누끼는 사진을 통째로 보여 자르지 않는다 */
	public boolean crops() {
		return this != NONE && this != SCREEN && this != CUTOUT;
	}

	/** 사진을 꽉 채우고 띠 위에 글을 쓰는 배치 */
	public boolean fullBleed() {
		return this == FULL || this == FULL_TOP;
	}

	/** 사진을 꽉 채우고 옆 빈 곳의 글 상자에 글을 쓰는 배치 */
	public boolean beside() {
		return this == BESIDE_RIGHT || this == BESIDE_LEFT;
	}

	/** 사진을 꽉 채우고 색 띠·상자 없이 사진 위에 바로 글을 쓰는 배치 (룩북형) */
	public boolean caption() {
		return this == CAPTION || this == CAPTION_TOP;
	}

	/** 글 칸이 좁아 넘치면 다시 그릴 배치 (좌우로 나눈 칸·옆 글 상자는 위아래 분할로). 없으면 자기 자신 */
	public PhotoPlacement roomier() {
		return this == SIDE || beside() || fullBleed() ? TOP : this;
	}

	/** 사진 칸과 글 칸이 나뉘는 배치 (글이 사진 위에 올라가지 않는다) */
	public boolean split() {
		return this == TOP || this == SIDE || this == CUTOUT;
	}
}
