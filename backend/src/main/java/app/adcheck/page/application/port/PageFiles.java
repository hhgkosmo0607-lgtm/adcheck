package app.adcheck.page.application.port;

import java.util.List;
import java.util.UUID;

import app.adcheck.shared.domain.UserId;

/** 상세페이지 이미지 저장과 제품 사진 읽기. */
public interface PageFiles {

	/**
	 * 새 이미지를 이번 시도만의 폴더에 순서대로 저장한다. 예전 이미지는 지우지 않는다:
	 * 글 저장이 성공한 뒤 {@link #delete}로 지운다 (다른 서버가 작업을 회수했으면 그쪽 이미지를 건드리지 않는다).
	 * @return 저장 경로
	 */
	List<String> write(UserId user, UUID pageId, List<byte[]> jpegs);

	/** 파일들을 지운다 (없는 것은 넘어간다) */
	void delete(List<String> paths);

	byte[] photo(String storagePath);

	/** 글 하나의 파일이 모이는 폴더 */
	static String folder(UserId user, UUID pageId) {
		return "%s/pages/%s/".formatted(user.value(), pageId);
	}
}
