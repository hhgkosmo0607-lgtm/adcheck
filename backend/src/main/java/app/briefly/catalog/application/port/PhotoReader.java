package app.briefly.catalog.application.port;

import java.util.List;

import app.briefly.ad.domain.context.AdContext;

/** AI에 보낼 제품 사진을 읽고 줄인다. */
public interface PhotoReader {
	record Photo(byte[] bytes, String contentType) {}
	List<Photo> photos(AdContext ctx);
}
