package app.briefly.page.application.port;

import java.util.List;
import java.util.UUID;

import app.briefly.shared.domain.UserId;

/** 상세페이지 이미지 저장과 제품 사진 읽기. */
public interface PageFiles {

	/** 그 글의 예전 이미지를 지우고 새 이미지를 순서대로 저장한다. @return 저장 경로 */
	List<String> replace(UserId user, UUID pageId, List<byte[]> jpegs);

	byte[] photo(String storagePath);

	/** 글 하나의 파일이 모이는 폴더 */
	static String folder(UserId user, UUID pageId) {
		return "%s/pages/%s/".formatted(user.value(), pageId);
	}
}
