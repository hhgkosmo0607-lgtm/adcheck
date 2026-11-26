package app.briefly.ad.adapter.out.photo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import app.briefly.ad.application.port.PhotoSource;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.platform.storage.FileStorage;
import app.briefly.shared.domain.PhotoPaths;
/** 저장소 사진 읽기·누끼 만들기·원본 옆 캐시. */
public class StoredPhotoSource implements PhotoSource {
	private static final Logger log = LoggerFactory.getLogger(StoredPhotoSource.class);
	private final FileStorage storage;
	public StoredPhotoSource(FileStorage storage) { this.storage = storage; }
	public byte[] get(String path) { return storage.get(path); }
	/** 누끼본: 저장해 둔 게 있으면 그것을, 없으면 만들어 저장한다. 지울 수 없는 사진이면 bytes가 null */
	public RenderInput.Image cutout(AdPhoto a, RenderInput.Image original) {
		String path = PhotoPaths.cutout(a.storagePath());
		try {
			byte[] saved = storage.get(path);
			if (saved != null && saved.length > 0) return new RenderInput.Image(saved, "image/png");
		} catch (RuntimeException e) {
			// 아직 없음
		}
		byte[] png = Cutout.removeSolidBackground(original.bytes());
		if (png == null) {
			log.info("누끼: 배경이 한 색이 아니라 원본을 씁니다 ({})", a.originalName());
			return new RenderInput.Image(null, null);
		}
		storage.put(path, png, "image/png");
		return new RenderInput.Image(png, "image/png");
	}

}
