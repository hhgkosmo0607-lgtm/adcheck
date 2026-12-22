package app.adcheck.support;

import java.util.List;

import app.adcheck.page.application.port.StockPhotos;
import app.adcheck.page.domain.StockPhoto;

/** web/public/examples/photos/README.md의 로컬 견본. 작가를 지어내지 않고 원문을 연결한다. */
public final class DemoStockPhotos implements StockPhotos {
	@Override
	public List<StockPhoto> search(String sceneQuery) {
		return List.of(sample("app-1", "11288110"), sample("app-2", "15549074"), sample("app-3", "8373964"),
				sample("fashion-1", "14641423"), sample("fashion-2", "14641424"), sample("fashion-3", "14641430"));
	}

	private static StockPhoto sample(String file, String id) {
		String page = StockPhoto.PEXELS_URL + "photo/" + id + "/";
		return new StockPhoto("DEMO", id, "로컬 예시", page, page, "/examples/photos/" + file + ".jpg", true);
	}
}
