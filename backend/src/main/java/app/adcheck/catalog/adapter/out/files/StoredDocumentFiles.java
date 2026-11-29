package app.adcheck.catalog.adapter.out.files;

import org.springframework.stereotype.Component;

import app.adcheck.catalog.application.port.DocumentFiles;
import app.adcheck.platform.storage.FileStorage;

/** 자료 문서 원본을 비공개 파일 저장소에 둔다. 밖으로 내주는 주소는 만들지 않는다. */
@Component
public class StoredDocumentFiles implements DocumentFiles {

	private final FileStorage storage;

	public StoredDocumentFiles(FileStorage storage) {
		this.storage = storage;
	}

	@Override
	public void put(String path, byte[] bytes, String contentType) {
		storage.put(path, bytes, contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType);
	}

	@Override
	public byte[] read(String path) {
		return storage.get(path);
	}

	@Override
	public void delete(String path) {
		storage.delete(path);
	}
}
