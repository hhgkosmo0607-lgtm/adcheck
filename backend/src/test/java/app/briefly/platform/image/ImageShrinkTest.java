package app.briefly.platform.image;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.Color;
import org.junit.jupiter.api.Test;
import app.briefly.support.Samples;

/** 공용 사진 줄이기. 기존 PhotoPlannerTest에서 옮긴 검사다. */
class ImageShrinkTest {
	@Test
	void largePhotosAreShrunkBeforeSending() throws Exception {
		var img = ImageShrink.shrink(Samples.photo(Color.WHITE, Color.BLACK), "image/jpeg");
		var read = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(img.bytes()));
		assertThat(Math.max(read.getWidth(), read.getHeight())).isEqualTo(ImageShrink.MAX_SIDE);
		// 읽을 수 없는 형식은 원본 그대로
		byte[] webp = { 'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P' };
		assertThat(ImageShrink.shrink(webp, "image/webp").contentType()).isEqualTo("image/webp");
	}

}
