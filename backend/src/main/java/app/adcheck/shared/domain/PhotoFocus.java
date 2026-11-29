package app.adcheck.shared.domain;

/** 사진 왼쪽 위를 기준으로 한 주 피사체의 위치와 크기 (0~1 비율). */
public record PhotoFocus(double x, double y, double w, double h) {
	public PhotoFocus {
		if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(w) || !Double.isFinite(h)
				|| x < 0 || y < 0 || x > 1 || y > 1 || w <= 0 || h <= 0 || w > 1 || h > 1
				|| x + w > 1 || y + h > 1) {
			throw new IllegalArgumentException("피사체 위치는 사진 안에 있는 넓이가 있는 박스여야 해요");
		}
	}

	public double centerX() { return x + w / 2; }
	public double centerY() { return y + h / 2; }
}
