package app.briefly.catalog.adapter.in.web;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import app.briefly.catalog.application.port.PhotoFiles;

/** 웹 업로드를 유스케이스 입력으로 바꾼다. */
final class Uploads {

	/** 사진 한 장의 크기 한도. 스프링 multipart 한도는 자료 문서(30MB)에 맞춰져 있어 사진은 여기서 막는다 */
	static final long MAX_PHOTO_BYTES = 15L * 1024 * 1024;

	private Uploads() {}

	/** 사진 올리기 입력. 15MB를 넘으면 413 (ApiErrors가 안내 문구로 바꾼다) */
	static PhotoFiles.Upload read(MultipartFile file) {
		if (file.getSize() > MAX_PHOTO_BYTES) throw new MaxUploadSizeExceededException(MAX_PHOTO_BYTES);
		return new PhotoFiles.Upload() {
			public byte[] bytes() { return allBytes(file); }
			public String contentType() { return file.getContentType(); }
			public String originalName() { return file.getOriginalFilename(); }
		};
	}

	static byte[] allBytes(MultipartFile file) {
		try { return file.getBytes(); }
		catch (IOException e) { throw new UncheckedIOException(e); }
	}
}
