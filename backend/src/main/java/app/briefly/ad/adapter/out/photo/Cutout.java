package app.briefly.ad.adapter.out.photo;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;

import javax.imageio.ImageIO;

/**
 * 누끼(배경 지우기): 가장자리가 한 색인 사진(흰 배경·단색 스튜디오)에서 가장자리와 이어진 배경색을 투명하게 만든다.
 * AI 없이 서버에서 한다. 배경이 복잡한 사진(야외·생활 장면)은 지우지 않고 null을 돌려준다 → 원본을 그대로 쓴다.
 * 유료 배경 제거 모델을 붙이면 복잡한 배경도 지울 수 있다 (운영 키가 생기면, docs/progress 다음 할 일).
 */
public final class Cutout {

	private Cutout() {
	}

	/** 가장자리 색이 이만큼보다 고르게 퍼져 있으면 단색 배경이 아니라고 본다 (RGB 표준편차) */
	static final double MAX_EDGE_SPREAD = 24;
	/** 배경색과 이 거리 안이면 배경으로 지운다 (RGB 유클리드 거리) */
	static final double TOLERANCE = 42;
	/** 큰 사진은 긴 변을 이만큼으로 줄여서 처리한다 (카드에 들어가는 크기로 충분하고, 원본 크기로 하면 메모리를 많이 쓴다) */
	static final int MAX_SIDE = 1600;
	/** 이만큼 넘게 지워지거나 너무 적게 지워지면 제품까지 지웠거나 배경을 못 찾은 것 → 쓰지 않는다 */
	static final double MIN_CLEARED = 0.08, MAX_CLEARED = 0.92;

	/** @return 배경을 투명하게 만든 PNG, 지울 수 없으면 null */
	public static byte[] removeSolidBackground(byte[] image) {
		BufferedImage src;
		try {
			src = ImageIO.read(new ByteArrayInputStream(image));
		} catch (IOException e) {
			return null;
		}
		if (src == null) return null;
		src = shrink(src);
		int w = src.getWidth(), h = src.getHeight();
		if (w < 8 || h < 8) return null;

		// 1) 가장자리 색이 한 색인지
		double[] sum = new double[3];
		double[] sq = new double[3];
		int n = 0;
		for (int x = 0; x < w; x++) for (int y : new int[] { 0, h - 1 }) n += add(src.getRGB(x, y), sum, sq);
		for (int y = 1; y < h - 1; y++) for (int x : new int[] { 0, w - 1 }) n += add(src.getRGB(x, y), sum, sq);
		double[] mean = { sum[0] / n, sum[1] / n, sum[2] / n };
		double spread = Math.sqrt((sq[0] / n - mean[0] * mean[0] + sq[1] / n - mean[1] * mean[1] + sq[2] / n - mean[2] * mean[2]) / 3);
		if (spread > MAX_EDGE_SPREAD) return null;

		// 2) 가장자리에서 이어진 배경색만 지운다 (제품 안쪽의 흰 부분은 남는다)
		boolean[] bg = new boolean[w * h];
		var queue = new ArrayDeque<Integer>();
		for (int x = 0; x < w; x++) {
			seed(src, x, 0, w, mean, bg, queue);
			seed(src, x, h - 1, w, mean, bg, queue);
		}
		for (int y = 0; y < h; y++) {
			seed(src, 0, y, w, mean, bg, queue);
			seed(src, w - 1, y, w, mean, bg, queue);
		}
		int cleared = queue.size();
		while (!queue.isEmpty()) {
			int p = queue.poll();
			int x = p % w, y = p / w;
			int[][] next = { { x + 1, y }, { x - 1, y }, { x, y + 1 }, { x, y - 1 } };
			for (int[] q : next) {
				if (q[0] < 0 || q[1] < 0 || q[0] >= w || q[1] >= h) continue;
				int i = q[1] * w + q[0];
				if (bg[i] || distance(src.getRGB(q[0], q[1]), mean) > TOLERANCE) continue;
				bg[i] = true;
				cleared++;
				queue.add(i);
			}
		}
		double ratio = (double) cleared / (w * h);
		if (ratio < MIN_CLEARED || ratio > MAX_CLEARED) return null;

		// 3) 투명 PNG. 지운 곳과 맞닿은 테두리는 반투명으로 부드럽게
		var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int rgb = src.getRGB(x, y) & 0xFFFFFF;
				int alpha;
				if (bg[y * w + x]) alpha = 0;
				else if (touchesBackground(bg, x, y, w, h)) alpha = 160;
				else alpha = 255;
				out.setRGB(x, y, (alpha << 24) | rgb);
			}
		}
		try (var bytes = new ByteArrayOutputStream()) {
			ImageIO.write(out, "png", bytes);
			return bytes.toByteArray();
		} catch (IOException e) {
			return null;
		}
	}

	private static BufferedImage shrink(BufferedImage src) {
		int side = Math.max(src.getWidth(), src.getHeight());
		if (side <= MAX_SIDE) return src;
		double scale = (double) MAX_SIDE / side;
		int w = Math.max(1, (int) Math.round(src.getWidth() * scale)), h = Math.max(1, (int) Math.round(src.getHeight() * scale));
		var dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		var g = dst.createGraphics();
		g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return dst;
	}

	private static int add(int rgb, double[] sum, double[] sq) {
		int[] c = { (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF };
		for (int i = 0; i < 3; i++) {
			sum[i] += c[i];
			sq[i] += (double) c[i] * c[i];
		}
		return 1;
	}

	private static void seed(BufferedImage src, int x, int y, int w, double[] mean, boolean[] bg, ArrayDeque<Integer> queue) {
		int i = y * w + x;
		if (bg[i] || distance(src.getRGB(x, y), mean) > TOLERANCE) return;
		bg[i] = true;
		queue.add(i);
	}

	private static double distance(int rgb, double[] mean) {
		double r = ((rgb >> 16) & 0xFF) - mean[0], g = ((rgb >> 8) & 0xFF) - mean[1], b = (rgb & 0xFF) - mean[2];
		return Math.sqrt(r * r + g * g + b * b);
	}

	private static boolean touchesBackground(boolean[] bg, int x, int y, int w, int h) {
		return (x > 0 && bg[y * w + x - 1]) || (x < w - 1 && bg[y * w + x + 1]) || (y > 0 && bg[(y - 1) * w + x])
				|| (y < h - 1 && bg[(y + 1) * w + x]);
	}
}
