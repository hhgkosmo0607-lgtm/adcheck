package app.adcheck.ad.adapter.out.render;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import app.adcheck.ad.domain.photo.PhotoRules;
import app.adcheck.ad.domain.render.RenderInput;

/** 한 번 그릴 때 쓰는 파일과 같은 출처의 주소를 모은다. */
final class CardFiles {
	private final Map<String, RenderInput.Image> files = new HashMap<>();

	Map<String, RenderInput.Image> files() { return files; }

	String logo(RenderInput in) { return put("/logo", in.logo()); }

	RenderInput.Image main(RenderInput in) {
		return in.cardPhotos().get(1) != null ? in.cardPhotos().get(1)
				: in.cardPhotos().values().stream().findFirst().orElse(null);
	}

	String backdrop(RenderInput in, int card) {
		Integer source = PhotoRules.backdropCard(in.copy(), card, in.cardPhotos().keySet());
		return source == null ? null : put("/backdrop/" + card, in.cardPhotos().get(source));
	}

	String photo(RenderInput in, int index) { return put("/photo/" + index, in.cardPhotos().get(index)); }

	String html(String html) {
		return put("/card.html", new RenderInput.Image(html.getBytes(StandardCharsets.UTF_8), "text/html; charset=utf-8"));
	}

	private String put(String path, RenderInput.Image image) {
		if (image == null) return null;
		files.put(path, image);
		return CardHtml.ORIGIN + path;
	}
}
