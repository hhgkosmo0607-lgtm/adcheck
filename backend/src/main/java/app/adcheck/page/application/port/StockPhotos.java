package app.adcheck.page.application.port;

import java.util.List;

import app.adcheck.page.domain.StockPhoto;

/** 장면 검색 후보. 키가 없거나 제공자가 응답하지 않으면 빈 목록이다. */
public interface StockPhotos {
	List<StockPhoto> search(String sceneQuery);
}
