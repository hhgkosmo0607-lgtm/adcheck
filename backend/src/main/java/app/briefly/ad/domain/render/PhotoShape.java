package app.briefly.ad.domain.render;

import java.util.Locale;

import app.briefly.shared.domain.PhotoFocus;

/**
 * 카드에 넣을 사진의 크기와 제품(주 피사체) 위치. 사진을 칸에 맞춰 자를 때 제품이 어디에 오는지 여기서 계산한다.
 *
 * @param width  사진 가로(px). 모르면 0
 * @param height 사진 세로(px). 모르면 0
 * @param focus  제품 위치 (0~1 박스). 모르면 null
 */
public record PhotoShape(int width, int height, PhotoFocus focus) {

	/** 크기도 제품 위치도 모름 */
	public static final PhotoShape UNKNOWN = new PhotoShape(0, 0, null);
	/** 높이 ÷ 너비가 이보다 크면 세로로 긴 사진 (2:3·9:16). 3:4·4:5는 위아래로 나눠도 덜 잘린다 */
	private static final double TALL = 1.45;

	/** 세로로 긴 사진인지. 크기를 모르면 아니다 */
	public boolean tall() {
		return width > 0 && height > (double) width * TALL;
	}

	/** 크기와 제품 위치를 알아 제품 쪽으로 자를 수 있는지 */
	public boolean focused() {
		return focus != null && width > 0 && height > 0;
	}

	/** 사진을 가로 frameW(px)에 맞췄을 때 세로 길이(px). 칸이 이보다 높으면 사진을 키워 채워야 해 좌우 끝이 잘린다. 크기를 모르면 NaN */
	public double heightAt(double frameW) {
		return width > 0 && height > 0 ? frameW * height / width : Double.NaN;
	}

	/** 사진을 세로 frameH(px)에 맞췄을 때 가로 길이(px). 칸이 이보다 넓으면 위아래 끝이 잘린다. 크기를 모르면 NaN */
	public double widthAt(double frameH) {
		return width > 0 && height > 0 ? frameH * width / height : Double.NaN;
	}

	/**
	 * 사진을 frameW×frameH 칸에 빈 곳 없이 채울 때(cover), 제품을 가장 많이 보이게 잘라도 칸 밖으로 잘려 나가는 제품 넓이의 몫 (0~1).
	 * 제품이 칸에 다 들어가면 0. 크기·제품 위치를 모르면 알 수 없어 0으로 본다.
	 */
	public double cut(double frameW, double frameH) {
		if (!focused()) return 0;
		double scale = Math.max(frameW / width, frameH / height);
		return 1 - shown(frameW, focus.w() * width * scale) * shown(frameH, focus.h() * height * scale);
	}

	/** 길이 extent(px)인 제품 중 칸 길이 frame에 보이는 몫 */
	private static double shown(double frame, double extent) {
		return extent <= frame + 0.5 ? 1 : frame / extent;
	}

	/**
	 * 사진을 frameW×frameH 칸에 빈 곳 없이 채울 때(cover), 제품 가운데가 칸의 (aimX, aimY) 비율 자리에 가장 가깝게 오는 자르기.
	 * 사진 끝이 칸 안으로 들어오지 않게 끝에서 멈추고, 제품과 둘레 여백(칸 짧은 변의 margin 몫)은 칸 밖으로 밀어내지 않는다.
	 * 여백까지는 안 들어가면 남는 만큼만 양쪽에 나눠 주고, 제품도 안 들어가면 제품이 칸을 다 덮는 범위에서 겨눈 자리에 맞춘다
	 * (제품이 가장 많이 보이게). 칸을 채우는 배율보다 더 확대하지 않는다.
	 */
	public Crop crop(double frameW, double frameH, double aimX, double aimY, double margin) {
		if (!focused()) throw new IllegalStateException("사진 크기와 제품 위치가 있어야 자를 수 있어요");
		double scale = Math.max(frameW / width, frameH / height), pad = margin * Math.min(frameW, frameH);
		double w = width * scale, h = height * scale;
		double left = offset(frameW, w, focus.x(), focus.w(), aimX, pad);
		double top = offset(frameH, h, focus.y(), focus.h(), aimY, pad);
		return new Crop(false, left, top, left + focus.x() * w, top + focus.y() * h,
				left + (focus.x() + focus.w()) * w, top + (focus.y() + focus.h()) * h);
	}

	/** 여백 없이 자른다 (글 자리가 제품을 가리는지 볼 때) */
	public Crop crop(double frameW, double frameH, double aimX, double aimY) {
		return crop(frameW, frameH, aimX, aimY, 0);
	}

	/**
	 * 사진 전체를 칸 안에 보이게(contain) 넣는다. 빈 곳은 그리는 쪽이 같은 사진을 흐리게 깔아 채운다 (나눈 칸의 최후 수단).
	 * 제품 박스는 칸 가운데에 놓인 사진 기준으로 계산한다.
	 */
	public Crop whole(double frameW, double frameH) {
		if (!focused()) throw new IllegalStateException("사진 크기와 제품 위치가 있어야 넣을 수 있어요");
		double scale = Math.min(frameW / width, frameH / height);
		double w = width * scale, h = height * scale, left = (frameW - w) / 2, top = (frameH - h) / 2;
		return new Crop(true, left, top, left + focus.x() * w, top + focus.y() * h,
				left + (focus.x() + focus.w()) * w, top + (focus.y() + focus.h()) * h);
	}

	/** 사진 끝과 제품(+여백)이 칸 안에 들어오는 범위에서 겨눈 자리에 가깝게 옮긴다. 제품이 칸보다 크면 제품이 칸을 다 덮는 범위에서 */
	private static double offset(double frame, double image, double start, double extent, double aim, double pad) {
		double min = frame - image, max = 0;
		// 여백까지 안 들어가면 남는 만큼만 양쪽에 똑같이 나눠 준다
		if (extent * image + 2 * pad > frame) pad = Math.max(0, (frame - extent * image) / 2);
		double lo = Math.max(0, start * image - pad), hi = Math.min(image, (start + extent) * image + pad);
		if (hi - lo <= frame) {
			min = Math.max(min, -lo);
			max = Math.min(max, frame - hi);
		} else {
			min = Math.max(min, frame - hi);
			max = Math.min(max, -lo);
		}
		return Math.max(min, Math.min(max, frame * aim - (start + extent / 2) * image));
	}

	/**
	 * 칸에 넣은 결과. whole이면 사진 전체 보이기(contain), 아니면 꽉 채워 자르기(cover).
	 * left·top은 사진 왼쪽 위가 칸 왼쪽 위에서 떨어진 거리(px, 자르기면 0 이하), product*는 칸 안에서 제품 박스의 왼쪽·위·오른쪽·아래(px).
	 */
	public record Crop(boolean whole, double left, double top, double productLeft, double productTop, double productRight,
			double productBottom) {

		/** CSS object-fit 값 */
		public String cssFit() {
			return whole ? "contain" : "cover";
		}

		/** CSS object-position 값 */
		public String cssPosition() {
			return whole ? "50% 50%" : String.format(Locale.ROOT, "%.1fpx %.1fpx", left, top);
		}

		/** 제품 박스 넓이 중 칸의 (x0, y0)~(x1, y1)(px) 네모에 드는 몫 (0~1). 글 자리에 얼마나 가리는지 */
		public double covered(double x0, double y0, double x1, double y1) {
			double w = Math.min(x1, productRight) - Math.max(x0, productLeft);
			double h = Math.min(y1, productBottom) - Math.max(y0, productTop);
			double area = (productRight - productLeft) * (productBottom - productTop);
			return w <= 0 || h <= 0 || area <= 0 ? 0 : w * h / area;
		}
	}
}
