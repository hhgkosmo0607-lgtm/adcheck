package app.briefly.ad.adapter.out.render;

import static app.briefly.ad.adapter.out.render.CardPage.div;

import java.util.List;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.context.AdBrand;
import app.briefly.ad.domain.context.AdProduct;
import app.briefly.ad.domain.look.CreativeChoice;
import app.briefly.ad.domain.render.LayoutSpec;
import app.briefly.ad.domain.render.Palette;
import app.briefly.ad.domain.render.PhotoPlacement;
import app.briefly.ad.domain.render.PhotoShape;
import app.briefly.ad.domain.render.PlacementPolicy;
import app.briefly.ad.domain.render.RenderInput;

/**
 * 카드 한 장의 HTML. 틀에 따라 혼합형({@link MixedCardHtml})·사진만({@link MinimalCardHtml})으로 보내고, 나머지 기본 틀 카드는 여기서 만든다.
 * 글자는 전부 이스케이프한다. 이미지·글꼴은 렌더러가 가로채 메모리에서 넘긴다.
 */
final class CardHtml {

	static final String ORIGIN = "https://render.briefly.local";

	private CardHtml() {
	}

	/** 사진 배치를 입력으로 고른다 (사진 크기·제품 위치를 모르는 것으로). */
	static String build(String css, CardCopy card, int ordinal, int total, AdBrand brand, AdProduct product,
			Palette colors, String photoUrl, String logoUrl, String layout, TemplateType template, String backdropUrl,
			boolean screens, RenderInput.Options options, String style) {
		var placement = PlacementPolicy.choose(template, card.role(), photoUrl != null,
				PhotoShape.UNKNOWN, screens, options, card.index());
		return build(css, card, ordinal, total, brand, product, colors, photoUrl, logoUrl, layout, template, backdropUrl,
				placement, options, style);
	}

	/**
	 * @param ordinal     같은 역할 카드 중 몇 번째인지 (장점 1, 2, 3 ...)
	 * @param backdropUrl 표지 사진. 사진 없는 진한 카드와 나눈 글 칸의 흐린 배경 질감으로 깔아 사진 카드들과 한 세트로 보이게 한다 (없으면 단색)
	 * @param placement   사진과 글을 놓는 방법 ({@link PlacementPolicy#choose}). 사진이 없으면 NONE
	 * @param options     광고 옵션: 가격 표시, 예시에서 고른 사진 높이·순서, 혼합형 자료
	 */
	static String build(String css, CardCopy card, int ordinal, int total, AdBrand brand, AdProduct product,
			Palette colors, String photoUrl, String logoUrl, String layout, TemplateType template, String backdropUrl,
			PhotoPlacement placement, RenderInput.Options options, String style) {
        String html = buildStyled(css, card, ordinal, total, brand, product, colors, photoUrl, logoUrl,
                layout, template, backdropUrl, placement, options, style);
        return html.replace("class=\"card", "class=\"card" + options.styleClass())
                .replace(":root{", ":root{" + options.typography());
    }

    private static String buildStyled(String css, CardCopy card, int ordinal, int total, AdBrand brand, AdProduct product,
            Palette colors, String photoUrl, String logoUrl, String layout, TemplateType template, String backdropUrl,
            PhotoPlacement placement, RenderInput.Options options, String style) {
        if (photoUrl == null) placement = PhotoPlacement.NONE;
		if (template.usesRoleSlots()) return MixedCardHtml.build(css, card, brand, product, colors, photoUrl, placement, options);
		if (template.minimalPhotos())
			return MinimalCardHtml.build(css, card, colors, photoUrl, placement == PhotoPlacement.SCREEN || options.cutout(card.index()));
		boolean photo = placement != PhotoPlacement.NONE;
		boolean screen = placement == PhotoPlacement.SCREEN;
		boolean cover = card.role() == CardRole.COVER;
		boolean fixed = card.role().fixedLayout();
		boolean cutout = placement == PhotoPlacement.CUTOUT;
		boolean split = placement.split();
		boolean photoBrand = cover && photo && !screen && !placement.caption() && placement != PhotoPlacement.FULL_TOP;
		// 틀·사용자 배치가 정한 사진 위 글에는 분위기 상자와 글 모양 상자를 쓰지 않는다
		boolean locked = PlacementPolicy.overlayLocked(template, options, placement);
		boolean styled = placement == PhotoPlacement.OVERLAY && !locked;
		boolean bubble = styled && "bubble".equals(style);
		// 사진 없는 카드는 진한 브랜드 색과 밝은 톤을 번갈아 (표지·구매 안내는 항상 진한 색). 누끼 카드는 밝은 단색 위에
		boolean light = cutout || !photo && !fixed && card.index() % 2 == 1;
		// 레이아웃 변형은 칸 크기와 글자 수가 같은 배치만 바꾼다 ("fixed"는 표지·구매 안내)
		String cls = String.join(" ", List.of("card", card.role().name().toLowerCase(),
				split ? "split" : photo ? "with-photo" : "no-photo", light ? "light" : "brand",
				"l-" + (layout == null ? "fixed" : layout), "t-" + template.name().toLowerCase())) + (screen ? " screen" : "")
				+ (placement == PhotoPlacement.SIDE ? " side" : "") + (placement.fullBleed() ? " full-bleed" : "") + (placement == PhotoPlacement.FULL_TOP ? " band-top" : "")
				+ (placement.caption() ? " caption" + (placement == PhotoPlacement.CAPTION_TOP ? " caption-top" : "") : "")
				+ (placement.beside() ? " beside " + (placement == PhotoPlacement.BESIDE_RIGHT ? "text-right" : "text-left") : "")
				+ (locked ? " overlay-locked" + (placement.caption() ? "" : " caption") : "")
				+ (cutout ? " cutout" : "") + (styled ? " s-" + (style == null ? "shadow" : style) : "");
		if (split && options.creativeChoice() != null) cls += " creative " +
				(options.creativeChoice().layout() == CreativeChoice.Layout.PHOTO_FIRST ? "photo-first" : "copy-first");

		var h = CardPage.open(css, CardPage.colors(colors));
		h.append("<div class=\"").append(cls).append("\"");
		if (split && options.creativeChoice() != null) h.append(" style=\"--creative-photo:")
				.append((int) Math.round(options.creativeChoice().photoMin() * LayoutSpec.HEIGHT)).append("px\"");
		h.append(">");
		if ((screen || split && !cutout || !photo && !light && !cover) && backdropUrl != null) {
			h.append("<img class=\"backdrop\" src=\"").append(backdropUrl).append("\"><div class=\"tint\"></div>");
		}
		if (screen) {
			h.append("<div class=\"device\"><div class=\"frame\"><img class=\"screen-shot\" src=\"").append(photoUrl)
					.append("\"></div></div>");
		} else if (split) {
			h.append("<div class=\"area\"><img class=\"area-shot\" src=\"").append(photoUrl).append("\"></div>");
		} else if (photo) {
			h.append("<img class=\"photo\" src=\"").append(photoUrl).append("\">");
			if (placement == PhotoPlacement.SHADED) h.append("<div class=\"shade\"></div>");
			if (placement.caption() || locked) h.append("<div class=\"veil\"></div>");
		}
		if (logoUrl != null && fixed && !(cover && photo && !screen)) {
			h.append("<img class=\"logo\" src=\"").append(logoUrl).append("\">");
		}
		// 사진 없는 장점 카드: 큰 장식 번호 (지식 카드는 제목에 번호가 있어 겹치므로 뺀다)
		if (!photo && card.role() == CardRole.BENEFIT) {
			h.append(div("bignum", "%02d".formatted(ordinal)));
		}
		if (photoBrand) h.append(div("eyebrow cover-brand on-photo", brand.name()));
		// 나눈 글 칸·옆 글 상자는 칸 크기가 정해져 있어 칸 전체도 넘침 검사(자동 맞춤) 대상
		h.append(split || placement.beside() || placement.fullBleed() || placement.caption() || locked ? "<div class=\"panel fit\">" : "<div class=\"panel\">");
		String eyebrow = cover ? (photoBrand ? null : brand.name()) : eyebrow(card, ordinal);
		if (eyebrow != null) h.append(div(cover ? "eyebrow cover-brand in-band" : "eyebrow", eyebrow));
		h.append(div("title fit", card.text("title")));
		if (bubble) h.append("<div class=\"bubble-copy\">");
		if (card.text("subtitle") != null) h.append(div("subtitle fit", card.text("subtitle")));
		if (card.text("body") != null) h.append(div("body fit", card.text("body")));
		if (bubble) h.append("</div>");
		if (card.role().carriesProduct() && product != null) {
			h.append("<div class=\"cta-box\">");
			if (product != null) {
				h.append(div("product fit", product.name()));
				if (product.displayPrice() != null && options.showPrice()) h.append(div("price", product.displayPrice()));
				if (product.salesUrl() != null && card.needsProfileLink()) h.append(div("link", "프로필 링크에서 확인하세요"));
			}
			h.append("</div>");
		}
		h.append("</div>");
		if (card.role().showsBrand() && !cover && brand.name() != null) h.append(div("footer", brand.name()));
		h.append("</div></body></html>");
		return h.toString();
	}

	private static String eyebrow(CardCopy card, int ordinal) {
		return switch (card.role()) {
			case BENEFIT -> "POINT %02d".formatted(ordinal);
			case KNOWLEDGE -> "%02d".formatted(ordinal);
			case HOW_TO -> "HOW TO";
			default -> null;
		};
	}
}
