package app.adcheck.catalog.application.port;

import java.util.UUID;

import app.adcheck.shared.domain.UserId;

/** 자료 문서 원본의 저장·읽기·삭제. 사용자 저장 공간에 둔다. */
public interface DocumentFiles {

	void put(String path, byte[] bytes, String contentType);

	byte[] read(String path);

	void delete(String path);

	/** 문서 원본의 저장 경로. 제품 폴더 아래라 브랜드를 지울 때 함께 정리된다 */
	static String path(UserId user, UUID productId, UUID documentId, String extension) {
		return "%s/products/%s/documents/%s.%s".formatted(user.value(), productId, documentId, extension);
	}

	/** 브랜드에 한꺼번에 올린 문서 원본의 저장 경로. 브랜드 폴더 아래라 브랜드를 지울 때 함께 정리된다 */
	static String brandPath(UserId user, UUID brandId, UUID documentId, String extension) {
		return "%s/brands/%s/documents/%s.%s".formatted(user.value(), brandId, documentId, extension);
	}
}
