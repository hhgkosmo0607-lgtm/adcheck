package app.briefly.ad.adapter.out.render;

import static app.briefly.ad.adapter.out.render.CardPage.div;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.render.Palette;

/** 사진만 구성의 카드 한 장의 HTML. 사진은 카드를 꽉 채워 자르고, 앱 캡처·누끼(whole)만 잘리지 않게 통째로 보여 준다. 글 없는 카드에는 장식과 번호도 넣지 않는다. */
final class MinimalCardHtml {

	private MinimalCardHtml() {
	}

	static String build(String css, CardCopy card, Palette colors, String photoUrl, boolean whole) {
		var h = CardPage.open(css, "--bg:" + colors.background() + ";--fg:#fff;");
		h.append("<div class=\"card minimal-photo").append(whole ? " whole" : "").append("\">");
		if (photoUrl != null) h.append("<img class=\"minimal-image\" src=\"").append(photoUrl).append("\">");
		if (!card.slots().isEmpty()) {
			h.append("<div class=\"minimal-copy\">")
					.append(div("minimal-title fit", card.text("title")))
					.append(div("minimal-subtitle fit", card.text("subtitle"))).append("</div>");
		}
		return h.append("</div></body></html>").toString();
	}
}
