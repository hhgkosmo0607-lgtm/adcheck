package app.briefly.ad.adapter.out.render;

import static app.briefly.ad.adapter.out.render.CardPage.div;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.context.AdBrand;
import app.briefly.ad.domain.context.AdProduct;
import app.briefly.ad.domain.render.Palette;
import app.briefly.ad.domain.render.PhotoPlacement;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.shared.domain.ProductSpecs;

/**
 * 혼합형 카드 한 장의 HTML. 예시 카드의 비율을 카드 크기로 옮긴 고정 배치다. 표지·장면은 사진을 꽉 채우고 띠 위에 글(제품이 아래면 띠가 위),
 * 나머지는 위 사진·아래 글. 역할마다 다른 칸(후기 따옴표·출처, 혜택 가격·기간, 상세 표, 구매 안내 제품)을 여기서 그린다.
 */
final class MixedCardHtml {

	private MixedCardHtml() {
	}

	static String build(String css, CardCopy card, AdBrand brand, AdProduct product,
			Palette colors, String photoUrl, PhotoPlacement placement, RenderInput.Options options) {
		var h = CardPage.open(css, CardPage.colors(colors));
		h.append("<div class=\"card mixed mixed-").append(card.role().name().toLowerCase())
				.append(photoUrl == null ? " no-photo" : " with-photo")
				.append(placement.fullBleed() ? " full-bleed" : placement.split() ? " split" : "")
				.append(placement == PhotoPlacement.FULL_TOP ? " band-top" : "").append("\">");
		boolean adaptive = photoUrl != null && card.role().adaptsPhotoPanel() && placement.split();
		boolean brandInBand = card.role().showsBrand() && placement == PhotoPlacement.FULL_TOP;
		if (adaptive) h.append("<div class=\"area\">");
		if (photoUrl != null) h.append("<img class=\"mixed-photo\" src=\"").append(photoUrl).append("\">");
		if (adaptive) h.append("</div>");
		// 사진형 모양 카드: 글 없이 사진만
		if (card.role() == CardRole.PHOTO) return h.append("</div></body></html>").toString();
		if (card.role().showsBrand() && !brandInBand) h.append(div(card.role() == CardRole.COVER && photoUrl != null ? "mixed-brand on-photo" : "mixed-brand", brand.name()));
		h.append("<div class=\"mixed-copy fit\">");
		if (brandInBand) h.append(div("mixed-brand in-band", brand.name()));
		if (card.role() == CardRole.QUOTE) h.append(div("quote-mark", "“"));
		h.append(div("title fit", card.text("title")));
		// 상세 카드는 제목과 입력 그대로의 표만 그린다 (다른 칸이 남아 있어도 그리지 않는다)
		boolean spec = card.role() == CardRole.SPEC;
		var extras = options.extras();
		boolean offer = card.role() == CardRole.TERMS && extras != null && extras.offer() != null;
		if (card.text("subtitle") != null && !spec) h.append(div("subtitle fit", card.text("subtitle")));
		if (card.text("body") != null && !spec && !offer) h.append(div("body fit", card.text("body")));
		if (card.role() == CardRole.QUOTE && extras != null && extras.review() != null)
			h.append(div("mixed-source fit", extras.review().sourceUrl()));
		if (offer) {
			var texts = extras.offer().requiredText(true);
			h.append(div("mixed-regular fit", texts.getFirst()));
			h.append(div("mixed-sale fit", texts.get(1)));
			h.append(div("mixed-dates fit", texts.get(2)));
			h.append(div("mixed-conditions fit", extras.offer().conditions()));
		}
		if (spec) {
			// 표의 항목·내용은 제품 상세 정보를 입력 그대로 그린다 (AI 글이 아님)
			h.append(denseSpecs(options.specs()) ? "<div class=\"mixed-specs dense\">" : "<div class=\"mixed-specs\">");
			for (var line : options.specs().lines())
				h.append("<div class=\"mixed-spec-row\">").append(div("mixed-spec-label", line.label()))
						.append(div("mixed-spec-value", line.value())).append("</div>");
			h.append("</div>");
		}
		if (card.role().carriesProduct() && product != null) {
			h.append(div("mixed-product fit", product.name()));
			if (options.showPrice()) h.append(div("mixed-price fit", product.displayPrice()));
			if (card.needsProfileLink()) h.append(div("mixed-link fit", "프로필 링크에서 확인하세요"));
		}
		h.append("</div>");
		if (card.role() == CardRole.TERMS) h.append(div("mixed-badge", "혜택"));
		return h.append("</div></body></html>").toString();
	}

	/**
	 * 상세 표가 길면 글자를 줄인다. 기본 글자 크기에서 항목은 한 줄 8자·내용은 17자 안팎이라, 접힌 줄을 합쳐 8줄이 넘으면
	 * 작은 글자로 6줄·항목 20자·내용 40자까지 넘치지 않게 한다 (-Prender 시험).
	 */
	static boolean denseSpecs(ProductSpecs specs) {
		return specs.lines().stream().mapToInt(l -> Math.max(wrapped(l.label(), 8), wrapped(l.value(), 17))).sum() > 8;
	}

	private static int wrapped(String text, int perLine) {
		return Math.max(1, (text.codePointCount(0, text.length()) + perLine - 1) / perLine);
	}
}
