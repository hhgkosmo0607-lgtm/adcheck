package app.adcheck.ad.adapter.out.render;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import app.adcheck.ad.domain.render.PhotoShape;
import app.adcheck.ad.domain.render.RenderInput;

/** 사진의 가로·세로 크기를 파일 머리만 읽어 제품 위치와 함께 {@link PhotoShape}로. 읽지 못하는 형식(webp 등)이면 크기 0×0. */
final class PhotoSize {
	private PhotoSize() {
	}

	static PhotoShape of(RenderInput.Image image) {
		if (image == null) return PhotoShape.UNKNOWN;
		try (var in = ImageIO.createImageInputStream(new ByteArrayInputStream(image.bytes()))) {
			var readers = in == null ? null : ImageIO.getImageReaders(in);
			if (readers == null || !readers.hasNext()) return new PhotoShape(0, 0, image.focus());
			var reader = readers.next();
			try {
				reader.setInput(in, true, true);
				return new PhotoShape(reader.getWidth(0), reader.getHeight(0), image.focus());
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException e) {
			return new PhotoShape(0, 0, image.focus());
		}
	}
}
