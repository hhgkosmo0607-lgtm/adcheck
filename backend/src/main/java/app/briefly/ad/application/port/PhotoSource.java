package app.briefly.ad.application.port;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.render.RenderInput;
/** 사진 파일 읽기와 캐시한 누끼본. 지울 수 없으면 이미지 bytes가 null. */
public interface PhotoSource {
	byte[] get(String path);
	RenderInput.Image cutout(AdPhoto photo, RenderInput.Image original);
}
