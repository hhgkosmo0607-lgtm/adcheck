package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.render.Palette;
import app.briefly.ad.domain.render.PhotoPlacement;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.support.Samples;

/** 두 틀의 브랜드·근거 표시·구매 안내와 AI 디자인 채울 값을 검사한다. */
class CardPolishHtmlTest {
	@Test
	void bothTemplatesShowBrandOnlyOnCoverAndCtaWithOrWithoutPhotos() {
		for (var template : List.of(TemplateType.PRODUCT_INTRO, TemplateType.MIXED))
		for (var role : CardRole.values())
		for (boolean photo : List.of(true, false)) {
			String html = html(template, card(role, "사용해 보세요"), photo);
			assertThat(html.contains(Samples.brand().name())).as("%s %s photo=%s", template, role, photo)
					.isEqualTo(role == CardRole.COVER || role == CardRole.CTA);
			assertThat(html).doesNotContain("mixed-proof", "등록한 특징·근거");
			if (role == CardRole.CTA) assertThat(html).contains(template.usesRoleSlots() ? "mixed-brand" : "footer");
		}
	}

	@Test
	void bothTemplatesAndAiFillsUseSameProfileLinkRule() {
		for (String text : List.of("프로필 링크에서 확인해 보세요", "프로필링크 확인", "색을 골라 보세요")) {
			var card = card(CardRole.CTA, text);
			boolean expected = text.equals("색을 골라 보세요");
			for (var template : List.of(TemplateType.PRODUCT_INTRO, TemplateType.MIXED)) {
				String html = html(template, card, false);
				assertThat(html.contains("프로필 링크에서 확인하세요")).as(template.name()).isEqualTo(expected);
				assertThat(html).contains(Samples.product().name(), Samples.product().price());
			}
			var fills = CardFills.fills(Samples.brand(), Samples.product(), card, 6, 1, true);
			assertThat(fills.containsKey("link")).isEqualTo(expected);
			assertThat(fills).containsKeys("product", "price");
			assertThat(CardFills.allowedFills(CardRole.CTA, true)).contains("link", "product", "price");
		}
	}

	@Test
	void topBandKeepsBrandInsideCopyBeforeTitle() {
		String html = CardHtml.build("", card(CardRole.COVER, "선명한 색"), 1, 6,
				Samples.brand(), Samples.product(), Palette.forBrand(null), "photo.jpg", null, "fixed",
				TemplateType.MIXED, null, PhotoPlacement.FULL_TOP, RenderInput.Options.DEFAULT, null);
		assertThat(html).contains("<div class=\"mixed-copy fit\"><div class=\"mixed-brand in-band\">");
	}

	@Test
	void allBasicCoversUseFlatBrandAndKeepTopBandBrandInCopy() {
		for (var template : List.of(TemplateType.PRODUCT_INTRO, TemplateType.INFO,
				TemplateType.APP_SHOWCASE, TemplateType.FASHION_LOOK)) {
			for (var placement : List.of(PhotoPlacement.TOP, PhotoPlacement.FULL)) {
				String html = CardHtml.build("", card(CardRole.COVER, "선명한 색"), 1, 6,
						Samples.brand(), Samples.product(), Palette.forBrand(null), "photo.jpg", null, "fixed",
						template, null, placement, RenderInput.Options.DEFAULT, null);
				assertThat(html).contains("class=\"eyebrow cover-brand on-photo\"");
				assertThat(html.indexOf(Samples.brand().name())).isLessThan(html.indexOf("<div class=\"panel"));
			}
			String top = CardHtml.build("", card(CardRole.COVER, "선명한 색"), 1, 6,
					Samples.brand(), Samples.product(), Palette.forBrand(null), "photo.jpg", null, "fixed",
					template, null, PhotoPlacement.FULL_TOP, RenderInput.Options.DEFAULT, null);
			assertThat(top).contains("<div class=\"panel fit\"><div class=\"eyebrow cover-brand in-band\">");
			String caption = CardHtml.build("", card(CardRole.COVER, "선명한 색"), 1, 6,
					Samples.brand(), Samples.product(), Palette.forBrand(null), "photo.jpg", null, "fixed",
					template, null, PhotoPlacement.CAPTION, RenderInput.Options.DEFAULT, null);
			assertThat(caption).contains("<div class=\"panel fit\"><div class=\"eyebrow cover-brand in-band\">");
		}
	}

	@Test
	void numericPriceUsesSameDisplayInBothTemplatesAndAiFills() {
		var product = Samples.product().withPrice("22000");
		var cta = card(CardRole.CTA, "원하는 색상을 골라 보세요");
		for (var template : List.of(TemplateType.PRODUCT_INTRO, TemplateType.MIXED)) {
			var html = CardHtml.build("", cta, 1, 6, Samples.brand(), product, Palette.forBrand(null), null, null,
					"fixed", template, null, false, RenderInput.Options.DEFAULT, null);
			assertThat(html).contains("22,000원");
		}
		assertThat(CardFills.fills(Samples.brand(), product, cta, 6, 1, true)).containsEntry("price", "22,000원");
		assertThat(product.price()).isEqualTo("22000");
	}

	private static CardCopy card(CardRole role, String body) {
		return new CardCopy(1, role, null, List.of(new SlotCopy("title", "가벼운 하루", List.of(), false),
				new SlotCopy("body", body, List.of(), false)));
	}

	private static String html(TemplateType template, CardCopy card, boolean photo) {
		return CardHtml.build("", card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand(null),
				photo ? "photo.jpg" : null, null, "fixed", template, null, false, RenderInput.Options.DEFAULT, null);
	}
}
