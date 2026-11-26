package app.briefly.catalog.adapter.out.photo;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import app.briefly.catalog.application.port.ImageInspector;

class ImageIoInspectorTest {
	private final ImageIoInspector inspector = new ImageIoInspector();

	@Test
	void readsJpegAndPngDimensions() throws Exception {
		for (String format : new String[] {"jpeg", "png"}) {
			var bytes = new ByteArrayOutputStream();
			ImageIO.write(new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB), format, bytes);
			assertThat(inspector.size(bytes.toByteArray(), "image/" + format)).isEqualTo(new ImageInspector.Size(640, 480));
		}
	}

	@Test
	void unreadableAndWebpImagesKeepUnknownDimensions() throws Exception {
		assertThat(inspector.size(new byte[] {1, 2, 3}, "image/png")).isNull();
		var bytes = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB), "png", bytes);
		assertThat(inspector.size(bytes.toByteArray(), "image/webp")).isNull();
	}
}
