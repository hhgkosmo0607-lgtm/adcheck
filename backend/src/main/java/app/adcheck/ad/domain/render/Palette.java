package app.adcheck.ad.domain.render;

/** 배경·글자 색 대비 계산 (WCAG 상대 휘도). 대비가 부족하면 배경을 어둡게 바꾼다. */
public record Palette(String background, String foreground) {

	public static final double MIN_CONTRAST = 4.5;
	public static final String DEFAULT_BG = "#1F2A44";

	/** 브랜드 색을 배경으로, 흰 글자를 쓴다. 대비가 4.5:1 미만이면 배경을 단계적으로 어둡게 한다. */
	public static Palette forBrand(String brandColor) {
		String bg = brandColor == null || !brandColor.matches("#[0-9a-fA-F]{6}") ? DEFAULT_BG : brandColor;
		Rgb rgb = Rgb.parse(bg);
		Rgb white = Rgb.parse("#FFFFFF");
		for (int i = 0; i < 40 && rgb.contrast(white) < MIN_CONTRAST; i++) {
			rgb = rgb.darker(0.92);
		}
		return new Palette(rgb.hex(), white.hex());
	}

	/**
	 * 밝은 톤: 브랜드 색을 흰색에 아주 옅게 섞은 배경 + 브랜드 색 글자. 사진 없는 카드가 이어질 때 번갈아 써서 단조로움을 줄인다.
	 * 글자 대비가 4.5:1 미만이면 글자를 어둡게 한다.
	 */
	public Palette light() {
		Rgb fg = Rgb.parse(background);
		Rgb bg = fg.onWhite(0.1);
		for (int i = 0; i < 40 && fg.contrast(bg) < MIN_CONTRAST; i++) {
			fg = fg.darker(0.9);
		}
		return new Palette(bg.hex(), fg.hex());
	}
}
