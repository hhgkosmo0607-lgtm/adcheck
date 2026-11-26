package app.briefly.catalog.adapter.in.web;

import java.io.IOException;
import java.io.UncheckedIOException;

import org.springframework.web.multipart.MultipartFile;

import app.briefly.catalog.application.port.PhotoFiles;

/** 웹 업로드를 유스케이스 입력으로 바꾼다. */
final class Uploads {
	private Uploads() {}
	static PhotoFiles.Upload read(MultipartFile file) {
		return new PhotoFiles.Upload() {
			public byte[] bytes() {
				try { return file.getBytes(); }
				catch (IOException e) { throw new UncheckedIOException(e); }
			}
			public String contentType() { return file.getContentType(); }
			public String originalName() { return file.getOriginalFilename(); }
		};
	}
}
