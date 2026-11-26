package app.briefly.platform.image;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;
import app.briefly.platform.ai.LlmImage;

/** AI 입력 사진을 긴 변 768 픽셀 JPEG로 줄인다. 읽지 못하는 형식은 그대로 둔다. */
public final class ImageShrink {
 public static final int MAX_SIDE = 768;
 private ImageShrink() {}
	public static LlmImage shrink(byte[] bytes, String contentType) {
		try {
			BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));
			if (src == null) return new LlmImage(bytes, contentType);
			double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(src.getWidth(), src.getHeight()));
			int w = Math.max(1, (int) Math.round(src.getWidth() * scale));
			int h = Math.max(1, (int) Math.round(src.getHeight() * scale));
			BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
			var g = dst.createGraphics();
			g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
			g.drawImage(src.getScaledInstance(w, h, Image.SCALE_SMOOTH), 0, 0, null);
			g.dispose();
			var out = new ByteArrayOutputStream();
			ImageIO.write(dst, "jpg", out);
			return new LlmImage(out.toByteArray(), "image/jpeg");
		} catch (IOException e) {
			return new LlmImage(bytes, contentType);
		}
	}

}
