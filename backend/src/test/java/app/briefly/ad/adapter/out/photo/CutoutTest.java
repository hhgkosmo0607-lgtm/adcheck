package app.briefly.ad.adapter.out.photo;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import app.briefly.support.Samples;

/** 누끼: 단색 배경만 지우고, 복잡한 배경은 건너뛴다. 제품 안쪽의 배경색과 같은 부분은 남는다. */
class CutoutTest {

	@Test
	void whiteStudioBackgroundBecomesTransparent() throws Exception {
		var img = new BufferedImage(200, 250, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(new Color(245, 245, 245));
		g.fillRect(0, 0, 200, 250);
		g.setColor(new Color(120, 80, 50));
		g.fillRect(60, 60, 80, 120);
		g.setColor(new Color(245, 245, 245)); // 제품 안쪽의 흰 무늬: 가장자리와 이어지지 않으니 남아야 한다
		g.fillRect(90, 100, 20, 20);
		g.dispose();
		byte[] png = Cutout.removeSolidBackground(jpg(img));
		assertThat(png).isNotNull();
		var out = ImageIO.read(new ByteArrayInputStream(png));
		assertThat(alpha(out, 5, 5)).isZero();
		assertThat(alpha(out, 100, 80)).isEqualTo(255);
		assertThat(alpha(out, 100, 110)).isEqualTo(255);
	}

	/** 큰 사진은 긴 변 1600px로 줄여서 처리한다 (서버 메모리) */
	@Test
	void bigPhotoIsShrunkBeforeCutting() throws Exception {
		var img = new BufferedImage(3200, 2400, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, 3200, 2400);
		g.setColor(new Color(40, 60, 90));
		g.fillOval(1000, 600, 1200, 1200);
		g.dispose();
		var out = ImageIO.read(new ByteArrayInputStream(Cutout.removeSolidBackground(jpg(img))));
		assertThat(out.getWidth()).isEqualTo(1600);
		assertThat(out.getHeight()).isEqualTo(1200);
	}

	@Test
	void busyBackgroundIsLeftAlone() {
		// 가장자리가 그라데이션(야외·생활 장면 같은)이면 지우지 않는다
		assertThat(Cutout.removeSolidBackground(Samples.photo(Color.ORANGE, Color.DARK_GRAY))).isNull();
	}

	private static int alpha(BufferedImage img, int x, int y) {
		return (img.getRGB(x, y) >>> 24) & 0xFF;
	}

	private static byte[] jpg(BufferedImage img) throws Exception {
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "png", out); // 손실 없는 PNG로 (JPEG 잡음 없이 경계를 정확히 본다)
		return out.toByteArray();
	}
}
