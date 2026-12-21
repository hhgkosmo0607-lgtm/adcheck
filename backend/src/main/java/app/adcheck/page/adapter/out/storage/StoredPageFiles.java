package app.adcheck.page.adapter.out.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import app.adcheck.page.application.port.PageFiles;
import app.adcheck.platform.storage.FileStorage;
import app.adcheck.shared.domain.UserId;

/** 상세페이지 이미지를 비공개 파일 저장소에 쓰고, 제품 사진을 읽는다. */
@Component
public class StoredPageFiles implements PageFiles {

	private final FileStorage storage;

	public StoredPageFiles(FileStorage storage) {
		this.storage = storage;
	}

	@Override
	public List<String> write(UserId user, UUID pageId, List<byte[]> jpegs) {
		// 시도마다 새 폴더: 회수당한 서버가 늦게 그려도 지금 글의 이미지를 덮어쓰거나 지우지 않는다
		String folder = PageFiles.folder(user, pageId) + UUID.randomUUID() + "/";
		var paths = new ArrayList<String>();
		try {
			for (int i = 0; i < jpegs.size(); i++) {
				String path = "%sdetail-%02d.jpg".formatted(folder, i + 1);
				storage.put(path, jpegs.get(i), "image/jpeg");
				paths.add(path);
			}
			return paths;
		} catch (RuntimeException failure) {
			try {
				storage.deleteAll(folder);
			} catch (RuntimeException cleanup) {
				failure.addSuppressed(cleanup);
			}
			throw failure;
		}
	}

	@Override
	public void delete(List<String> paths) {
		for (String path : paths) storage.delete(path);
	}

	@Override
	public byte[] photo(String storagePath) {
		return storage.get(storagePath);
	}
}
