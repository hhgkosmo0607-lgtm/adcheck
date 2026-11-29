package app.adcheck.catalog.application.port;

import java.time.Duration;

import app.adcheck.catalog.domain.PhotoRules;
import app.adcheck.shared.domain.UserId;

/** 사진 파일 저장·읽기·삭제와 임시 주소. */
public interface PhotoFiles {
	interface Upload {
		byte[] bytes();
		String contentType();
		String originalName();
	}
	record Stored(String path, String contentType) {}
	Stored store(UserId user, String folder, byte[] bytes, String type);
	default Stored store(UserId user, String folder, Upload file) {
		PhotoRules.extension(file.contentType());
		return store(user, folder, file.bytes(), file.contentType());
	}
	byte[] read(String path);
	void delete(String path);
	String url(String path, Duration duration);
}
