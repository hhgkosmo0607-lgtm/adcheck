package app.adcheck.ad.domain.render;

/** RGB 색과 WCAG 상대 휘도·대비 계산. */
public record Rgb(int red, int green, int blue) {

	public static Rgb parse(String hex) {
		int v = Integer.parseInt(hex.substring(1), 16);
		return new Rgb((v >> 16) & 0xff, (v >> 8) & 0xff, v & 0xff);
	}

	public String hex() {
		return "#%02X%02X%02X".formatted(red, green, blue);
	}

	public Rgb darker(double factor) {
		return new Rgb((int) (red * factor), (int) (green * factor), (int) (blue * factor));
	}

	/** 흰색에 이 색을 주어진 비율만큼 섞는다. */
	public Rgb onWhite(double ratio) {
		return new Rgb((int) Math.round(255 - (255 - red) * ratio),
				(int) Math.round(255 - (255 - green) * ratio),
				(int) Math.round(255 - (255 - blue) * ratio));
	}

	public double contrast(Rgb other) {
		double la = luminance(), lb = other.luminance();
		return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
	}

	private double luminance() {
		return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue);
	}

	private static double linear(int channel) {
		double s = channel / 255.0;
		return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
	}
}
