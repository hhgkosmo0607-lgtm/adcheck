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
	public List<String> replace(UserId user, UUID pageId, List<byte[]> jpegs) {
		String folder = PageFiles.folder(user, pageId);
		// 고친 뒤 장수가 줄면 예전 뒷장이 남으므로 폴더를 비우고 다시 쓴다
		storage.deleteAll(folder);
		var paths = new ArrayList<String>();
		for (int i = 0; i < jpegs.size(); i++) {
			String path = "%sdetail-%02d.jpg".formatted(folder, i + 1);
			storage.put(path, jpegs.get(i), "image/jpeg");
			paths.add(path);
		}
		return paths;
	}

	@Override
	public byte[] photo(String storagePath) {
		return storage.get(storagePath);
	}
}
