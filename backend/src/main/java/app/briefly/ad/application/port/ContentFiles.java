package app.briefly.ad.application.port;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.briefly.shared.domain.UserId;

/** 새 카드 이미지 파일을 저장한다. */
public interface ContentFiles {
	void put(String path, byte[] bytes, String contentType);

	/** 저장된 버전과 같은 경로 규칙으로 카드 순서대로 저장한다. */
	default List<String> saveCards(UserId user, UUID contentId, List<byte[]> jpegs) {
		List<String> paths = new ArrayList<>();
		for (int i = 0; i < jpegs.size(); i++) {
			String path = "%s/contents/%s/card-%02d.jpg".formatted(user, contentId, i + 1);
			put(path, jpegs.get(i), "image/jpeg");
			paths.add(path);
		}
		return paths;
	}
}
