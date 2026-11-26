package app.briefly.catalog.application.port;

/** 사진의 크기를 읽는다. 읽을 수 없는 형식이면 null을 돌려준다. */
public interface ImageInspector {
	record Size(int width, int height) {}
	Size size(byte[] bytes, String contentType);
}
