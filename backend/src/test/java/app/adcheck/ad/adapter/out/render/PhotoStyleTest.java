package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.look.CardStyle;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.render.LayoutChoice;
import app.adcheck.ad.domain.render.Palette;
import app.adcheck.ad.domain.render.PhotoPlacement;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.support.Samples;
import app.adcheck.ad.application.port.RenderException;

/** 크로미움 없이 사진 글 모양 선택과 적용 범위를 확인한다. */
class PhotoStyleTest {

    @Test
    void presetsAddTheirClassAndTypographyWhileOldOptionsStayUnstyled() {
        var card = Samples.productIntro().cards().getFirst();
        for (CardStyle style : CardStyle.values()) {
            var options = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, Set.of(), null, null, null, style);
            String html = CardHtml.build(":root{}", card, 1, 8, Samples.brand(), Samples.product(), Palette.forBrand(null),
                    "photo", null, "fixed", TemplateType.PRODUCT_INTRO, null, PhotoPlacement.TOP, options, "box");
            if (style != CardStyle.AUTO) assertThat(html).contains(style.cssClass(), style.titleFont());
            else assertThat(html).doesNotContain("style-auto", "--title-font");
        }
        assertThat(html(card, "photo", false, RenderInput.Options.DEFAULT, "fixed", "box")).doesNotContain("style-clean", "--title-font");
    }

    @Test
    void everyMoodLocksPhotoTextAndKeepsSplitDecoration() {
        for (var mood : CardStyle.values()) {
            for (var template : List.of(TemplateType.FASHION_LOOK, TemplateType.PRODUCT_INTRO)) {
                var options = new RenderInput.Options(RenderInput.TextLayout.OVERLAY, true, Set.of(), null, null, null, mood);
                var html = CardHtml.build("", Samples.productIntro().cards().getFirst(), 1, 6, Samples.brand(), Samples.product(),
                        Palette.forBrand(null), "photo", null, "fixed", template, null, false, options, "bubble");
                assertThat(html).contains("overlay-locked", "class=\"veil\"", "panel fit").doesNotContain("bubble-copy", " s-");
            }
            for (var template : List.of(TemplateType.PRODUCT_INTRO, TemplateType.MIXED)) {
                var options = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, Set.of(), null, null, null, mood);
                var split = CardHtml.build("", Samples.productIntro().cards().getFirst(), 1, 6, Samples.brand(), Samples.product(),
                        Palette.forBrand(null), "photo", null, "fixed", template, null, PhotoPlacement.TOP, options, null);
                assertThat(split).doesNotContain("overlay-locked", "class=\"veil\"");
            }
            assertThat(mood.bodyFont()).isEqualTo("Pretendard");
            assertThat(mood.bodyWeight()).isGreaterThanOrEqualTo(500);
        }
    }

	@Test
	void focusedLayoutsKeepTheirPhotoAndFitPanel() {
		var card = Samples.productIntro().cards().getFirst();
		for (var placement : List.of(PhotoPlacement.FULL_TOP, PhotoPlacement.BESIDE_LEFT, PhotoPlacement.BESIDE_RIGHT)) {
			String html = CardHtml.build("", card, 1, 8, Samples.brand(), Samples.product(), Palette.forBrand(null),
					"photo", null, "fixed", TemplateType.PRODUCT_INTRO, null, placement, RenderInput.Options.DEFAULT, "box");
			assertThat(html).contains("class=\"photo\"", "panel fit", card.text("title"))
					.doesNotContain(" s-box", "class=\"shade\"", "area-shot");
			assertThat(html).contains(placement == PhotoPlacement.FULL_TOP ? "full-bleed band-top"
					: placement == PhotoPlacement.BESIDE_LEFT ? "beside text-left" : "beside text-right");
		}
	}

	@Test
	void sameSeedAlwaysSelectsSameStyle() {
		for (String template : List.of("PRODUCT_INTRO", "INFO", "FASHION_LOOK", "APP_SHOWCASE")) {
			for (long seed : new long[] { Long.MIN_VALUE, -1, 0, 42, Long.MAX_VALUE }) {
				assertThat(new LayoutChoice(seed).style(TemplateType.valueOf(template))).isEqualTo(new LayoutChoice(seed).style(TemplateType.valueOf(template)));
			}
		}
	}

	@Test
	void differentSeedsReachEveryAllowedStyle() {
		for (String template : List.of("PRODUCT_INTRO", "INFO")) {
			assertThat(styles(template)).containsExactlyInAnyOrder("shadow", "box", "outline", "bubble", "quiet");
		}
		assertThat(styles("FASHION_LOOK")).containsExactlyInAnyOrder("quiet", "outline", "shadow");
		assertThat(styles("APP_SHOWCASE")).containsExactly("shadow");
	}

	/** 사용자가 '사진 위'를 고르면 분위기·글 모양이 상자를 만들지 않는다 */
	@Test
	void coverAndPhotoCardsUseSameStyleWithEveryLayout() {
		var overlay = new RenderInput.Options(RenderInput.TextLayout.OVERLAY, true, Set.of());
		for (String style : styles("PRODUCT_INTRO")) {
			for (String layout : List.of("fixed", "top", "bottom", "left", "center", "quote")) {
				for (var card : Samples.productIntro().cards().subList(0, 7)) {
					String html = html(card, "photo", false, overlay, layout, style);
					assertThat(html).contains("overlay-locked", "class=\"veil\"", "title fit", card.text("title")).doesNotContain(" s-");
					assertThat(html).doesNotContain("class=\"bubble-copy\"");
					// 사진을 어둡게 하는 그늘은 구매 안내·혜택 조건 카드에만
					assertThat(html).doesNotContain("class=\"shade\"", "photo-bg");
				}
			}
		}
	}

	/** 기본(자동)은 표지만 사진을 꽉 채운 띠 위에 글, 다른 사진 카드는 사진 칸·글 칸을 나눈다. 글 모양(s-*)은 쓰지 않는다 */
	@Test
	void autoSplitsPhotoCardsAndKeepsCoverFullBleed() {
		var cards = Samples.productIntro().cards();
		for (String style : styles("PRODUCT_INTRO")) {
			assertThat(html(cards.getFirst(), "photo", false, RenderInput.Options.DEFAULT, "fixed", style))
					.contains("full-bleed", "with-photo").doesNotContain(" s-", "class=\"shade\"", "area-shot");
			for (var card : cards.subList(1, 7)) {
				assertThat(html(card, "photo", false, RenderInput.Options.DEFAULT, "top", style))
						.contains(" split ", "area-shot", "panel fit").doesNotContain(" s-", "full-bleed", "class=\"photo\"");
			}
		}
	}

	/** 룩북형 사진 카드는 표지까지 사진을 꽉 채우고 글을 바로 얹는다: 카드 색 띠·글 상자·나눈 글 칸·그늘 없이 옅은 그늘(veil)만 */
	@Test
	void lookbookPhotoCardsHaveNoColoredBoxes() {
		var cards = Samples.fashionLook().cards();
		for (var card : cards.subList(0, 5)) {
			for (String style : styles("FASHION_LOOK")) {
				assertThat(CardHtml.build("", card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand("#1F2A44"),
						"photo", null, "top", TemplateType.FASHION_LOOK, "backdrop", false, RenderInput.Options.DEFAULT, style))
						.contains("with-photo", " caption", "class=\"photo\"", "class=\"veil\"", "panel fit")
						.doesNotContain("full-bleed", " split", "beside", " s-", "class=\"shade\"", "area-shot", "backdrop");
			}
		}
		assertThat(CardHtml.build("", cards.getLast(), 1, 6, Samples.brand(), Samples.product(), Palette.forBrand("#1F2A44"),
				"photo", null, "fixed", TemplateType.FASHION_LOOK, null, false, RenderInput.Options.DEFAULT, "shadow"))
				.contains("class=\"shade\"", "class=\"veil\"", " caption", "overlay-locked");
	}

	@Test
	void ctaNoPhotoSplitScreenAndCutoutKeepTheirHtml() {
		var cards = Samples.productIntro().cards();
		var cover = cards.getFirst();
		var separate = new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, Set.of());
		var cutout = new RenderInput.Options(RenderInput.TextLayout.OVERLAY, true, Set.of(1));
		for (String style : styles("PRODUCT_INTRO")) {
			assertUnchanged(cards.getLast(), "photo", false, RenderInput.Options.DEFAULT, style);
			assertUnchanged(cover, null, false, RenderInput.Options.DEFAULT, style);
			assertUnchanged(cover, "photo", true, RenderInput.Options.DEFAULT, style);
			assertUnchanged(cover, "photo", false, separate, style);
			assertUnchanged(cover, "photo", false, cutout, style);
		}
	}

	@Test
	void onlyPurchaseInfoCardsDarkenThePhoto() {
		var cta = Samples.productIntro().cards().getLast();
		var terms = new CardCopy(cta.index(), CardRole.TERMS, cta.photoKind(), cta.slots());
		for (var card : List.of(cta, terms)) {
			assertThat(html(card, "photo", false, RenderInput.Options.DEFAULT, "fixed", "box"))
					.contains("class=\"shade\"").doesNotContain(" s-");
		}
	}

	private static Set<String> styles(String template) {
		var styles = new HashSet<String>();
		for (long seed = 0; seed < 1000; seed++) styles.add(new LayoutChoice(seed).style(TemplateType.valueOf(template)));
		return styles;
	}

	private static void assertUnchanged(CardCopy card, String photo, boolean screen, RenderInput.Options options, String style) {
		assertThat(html(card, photo, screen, options, "fixed", style))
				.isEqualTo(html(card, photo, screen, options, "fixed", "shadow"))
				.doesNotContain(" s-", "bubble-copy");
	}

	private static String html(CardCopy card, String photo, boolean screen, RenderInput.Options options,
			String layout, String style) {
		return CardHtml.build("", card, 1, 8, Samples.brand(), Samples.product(), Palette.forBrand("#1F2A44"),
				photo, null, layout, TemplateType.PRODUCT_INTRO, null, screen, options, style);
	}
}
