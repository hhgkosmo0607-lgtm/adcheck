package app.briefly.ad.adapter.out.storage;

import org.springframework.stereotype.Component;

import app.briefly.ad.application.port.ContentFiles;
import app.briefly.platform.storage.FileStorage;

/** 카드 이미지를 비공개 파일 저장소에 쓴다. */
@Component
public class StoredContentFiles implements ContentFiles {
	private final FileStorage storage;
	public StoredContentFiles(FileStorage storage) {
		this.storage = storage;
	}

	public void put(String path, byte[] bytes, String contentType) {
		storage.put(path, bytes, contentType);
	}
}
