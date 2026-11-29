package app.adcheck.ad.domain.render;

/**
 * 기본 틀 카드의 배치 규격: 카드 크기, 띠 높이, 나눈 칸의 글 칸 몫, 가장자리 여백, 옆 글 상자 너비.
 * 배치를 고를 때({@link PhotoPlacement}·{@link PhotoFit})와 그릴 때(card.css)가 이 값 하나를 같이 쓴다.
 * card.css는 숫자를 직접 쓰지 않고, 렌더러가 이 값으로 만든 CSS 변수(--card-w 등)를 읽는다.
 */
public final class LayoutSpec {
	/** 카드 크기 (4:5, px) */
	public static final int WIDTH = 1080, HEIGHT = 1350;
	/** 카드 가장자리 여백 (카드 너비의 7%, px). 띠·나눈 글 칸·옆 글 상자의 양옆 여백 */
	public static final int GUTTER = 76;
	/** 꽉 채운 사진 위 글 띠 높이 (카드 높이의 몫). 아래 띠는 카드 아래 38%, 위 띠는 위 38% */
	public static final double BAND = 0.38;
	/** 모든 틀의 단색 띠 안 위아래 최소 여백과 사진 쪽 전환 길이. 띠 최대 높이는 BAND를 따른다. */
	public static final int BAND_PAD = 56, BAND_FADE = 88;
	/** 나눈 글 칸의 대칭 여백. 사진·글 몫은 고정 배치를 유지한다. */
	public static final int PANEL_PAD = 60;
	/** 감성 분위기의 낮은 띠 (px). 배치를 고를 때는 이보다 큰 기본 띠로 가림을 보므로 제품을 더 가리지 않는다 */
	public static final int QUIET_BAND = 410;
	/** 위아래로 나눈 카드의 글 칸 몫 (카드 높이). 글 칸은 글 양에 맞춰 이 안에서 줄고 남는 자리는 사진 칸 */
	public static final Share TOP_PANEL = new Share(0.22, 0.45);
	/** 혼합형 장점 카드의 글 칸 몫. 나머지는 사진 칸이다. */
	public static final Share MIXED_PANEL = new Share(0.30, 0.46);
	/** 혼합형 장점: 사진이 칸보다 이 배 넘게 가로로 넓으면 잘라 키우지 않고 사진 전체 + 뒤에 흐린 같은 사진으로 채운다 */
	public static final double WIDE_FILL = 1.08;
	/** 좌우로 나눈 카드의 글 칸 몫 (카드 너비) */
	public static final Share SIDE_PANEL = new Share(0.30, 0.50);
	/** 누끼 카드의 글 칸 몫 (사진 칸을 넓게 두는 고정 몫) */
	public static final Share CUTOUT_PANEL = new Share(0.40, 0.50);
	/** 감성 분위기의 위아래 분할 글 칸 몫 (고정) */
	public static final Share QUIET_PANEL = new Share(0.40, 0.40);
	/** 글 칸이 글에 맞춰 줄기 전에 어림한 사진 칸 (px): 위아래 분할은 카드 높이의 60%, 좌우 분할은 너비 560px(52%) */
	public static final int TOP_PHOTO_GUESS = HEIGHT * 3 / 5, SIDE_PHOTO_GUESS = 560;
	/** 옆 글 상자 너비 (px). 상자는 가장자리 여백 안쪽에 있다 */
	public static final int BESIDE_BOX = 420;
	/** 옆 글 상자가 차지하는 쪽 (카드 너비의 몫). 여백 + 상자(496px)를 반올림한 값으로 제품 가림을 본다 */
	public static final double BESIDE_SIDE = 0.46;

	/** 본문·부제의 최소 크기. 자동 맞춤도 이 아래로 줄이지 않는다 (1080px 기준). */
	public static final int BODY_MIN = 34;

	/** 룩북 가장자리 그늘의 기본·최대 농도와 흰 글 최소 대비. */
	public static final double VEIL_BASE = 0.4, VEIL_MAX = 0.65, TEXT_CONTRAST = 4.5;
	public static final double VEIL_HEIGHT = 0.46, VEIL_MIDDLE = 0.32, VEIL_STOP = 0.35;

	private LayoutSpec() {
	}

	/** 글 칸 몫의 범위 (0~1) */
	public record Share(double min, double max) {
	}
}
