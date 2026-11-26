package app.briefly.catalog.adapter.out.photo;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;
import app.briefly.catalog.application.port.ImageInspector;

/** ImageIO로 JPEG·PNG 크기를 읽는다. WebP는 기존처럼 크기 확인을 건너뛴다. */
@Component
public class ImageIoInspector implements ImageInspector {
	@Override
	public Size size(byte[] bytes, String contentType) {
		if (contentType.equals("image/webp")) return null;
		try {
			var image = ImageIO.read(new ByteArrayInputStream(bytes));
			return image == null ? null : new Size(image.getWidth(), image.getHeight());
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}
}
