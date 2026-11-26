package app.briefly.ad.application.port;

/** 렌더링 실패. 글자 넘침은 잘라내지 않고 실패로 처리한다. */
public class RenderException extends RuntimeException {

	public RenderException(String message) {
		super(message);
	}
}
