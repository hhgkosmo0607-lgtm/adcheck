package app.adcheck.catalog.adapter.out.files;

import java.time.Duration;
import java.util.UUID;

import org.springframework.stereotype.Component;

import app.adcheck.catalog.application.port.PhotoFiles;
import app.adcheck.catalog.domain.PhotoRules;
import app.adcheck.platform.storage.FileStorage;
import app.adcheck.platform.storage.SignedUrls;
import app.adcheck.shared.domain.UserId;

/** 사용자 폴더 아래 사진을 저장한다. */
@Component
public class ImageUploads implements PhotoFiles {
	private final FileStorage storage;
	private final SignedUrls urls;
	public ImageUploads(FileStorage storage, SignedUrls urls) { this.storage = storage; this.urls = urls; }
	public Stored store(UserId user, String folder, byte[] bytes, String type) {
		String ext = PhotoRules.extension(type);
		String path = "%s/%s/%s.%s".formatted(user, folder, UUID.randomUUID(), ext);
		storage.put(path, bytes, type);
		return new Stored(path, type);
	}
	public byte[] read(String path) { return storage.get(path); }
	public void delete(String path) { storage.delete(path); }
	public String url(String path, Duration duration) { return urls.url(path, duration); }
}
