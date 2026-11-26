package app.briefly.catalog.adapter.out.photo;

import java.util.List;

import org.springframework.stereotype.Component;

import app.briefly.ad.domain.context.AdContext;
import app.briefly.catalog.application.port.PhotoReader;
import app.briefly.platform.image.ImageShrink;
import app.briefly.platform.storage.FileStorage;

/** 장점 찾기에 쓰는 사진을 순서대로 읽는다 (맨 앞이 대표). */
@Component
public class StoredPhotoReader implements PhotoReader {
	private final FileStorage storage;
	public StoredPhotoReader(FileStorage storage) { this.storage = storage; }
	public List<Photo> photos(AdContext ctx) {
		return ctx.photos().stream().limit(15)
			.map(a -> ImageShrink.shrink(storage.get(a.storagePath()), a.contentType()))
			.map(i -> new Photo(i.bytes(), i.contentType())).toList();
	}
}
