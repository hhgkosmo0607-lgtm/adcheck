package app.briefly.ad.domain.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.TemplateType;

/** 옮기기 전 Colors·LayoutPicker가 낸 값을 고정한다. 크로미움 없이 확인한다. */
class RenderValuesTest {
	@Test
	void brandAndLightColorsKeepOriginalValues() {
		assertPalette(null, "#1F2A44", "#FFFFFF", "#E9EAEC", "#1F2A44");
		assertPalette("", "#1F2A44", "#FFFFFF", "#E9EAEC", "#1F2A44");
		assertPalette("oops", "#1F2A44", "#FFFFFF", "#E9EAEC", "#1F2A44");
		assertPalette("#123", "#1F2A44", "#FFFFFF", "#E9EAEC", "#1F2A44");
		assertPalette("#GGGGGG", "#1F2A44", "#FFFFFF", "#E9EAEC", "#1F2A44");
		assertPalette("#FFFFFF", "#747474", "#FFFFFF", "#F1F1F1", "#686868");
		assertPalette("#000000", "#000000", "#FFFFFF", "#E6E6E6", "#000000");
		assertPalette("#FFE66D", "#7F7335", "#FFFFFF", "#F2F1EB", "#72672F");
		assertPalette("#5B6B4E", "#5B6B4E", "#FFFFFF", "#EFF0ED", "#5B6B4E");
		assertPalette("#1F2A44", "#1F2A44", "#FFFFFF", "#E9EAEC", "#1F2A44");
		assertPalette("#E63946", "#D33440", "#FFFFFF", "#FBEBEC", "#BD2E39");
		assertPalette("#8ECAE6", "#547889", "#FFFFFF", "#EEF2F3", "#4B6C7B");
		assertPalette("#aBcDeF", "#5D7082", "#FFFFFF", "#EFF1F3", "#5D7082");
		assertPalette("#777777", "#6D6D6D", "#FFFFFF", "#F0F0F0", "#6D6D6D");
		assertPalette("#00FF00", "#007F00", "#FFFFFF", "#E6F2E6", "#007F00");
	}

	@Test
	void stylesKeepOriginalValuesForEveryTemplate() {
		assertEquals("box", new LayoutChoice(Long.MIN_VALUE).style(TemplateType.PRODUCT_INTRO));
		assertEquals("box", new LayoutChoice(Long.MIN_VALUE).style(TemplateType.INFO));
		assertEquals("quiet", new LayoutChoice(Long.MIN_VALUE).style(TemplateType.FASHION_LOOK));
		assertEquals("shadow", new LayoutChoice(Long.MIN_VALUE).style(TemplateType.APP_SHOWCASE));
		assertEquals("outline", new LayoutChoice(-42L).style(TemplateType.PRODUCT_INTRO));
		assertEquals("outline", new LayoutChoice(-42L).style(TemplateType.INFO));
		assertEquals("quiet", new LayoutChoice(-42L).style(TemplateType.FASHION_LOOK));
		assertEquals("shadow", new LayoutChoice(-42L).style(TemplateType.APP_SHOWCASE));
		assertEquals("bubble", new LayoutChoice(-1L).style(TemplateType.PRODUCT_INTRO));
		assertEquals("bubble", new LayoutChoice(-1L).style(TemplateType.INFO));
		assertEquals("outline", new LayoutChoice(-1L).style(TemplateType.FASHION_LOOK));
		assertEquals("shadow", new LayoutChoice(-1L).style(TemplateType.APP_SHOWCASE));
		assertEquals("bubble", new LayoutChoice(0L).style(TemplateType.PRODUCT_INTRO));
		assertEquals("bubble", new LayoutChoice(0L).style(TemplateType.INFO));
		assertEquals("outline", new LayoutChoice(0L).style(TemplateType.FASHION_LOOK));
		assertEquals("shadow", new LayoutChoice(0L).style(TemplateType.APP_SHOWCASE));
		assertEquals("box", new LayoutChoice(1L).style(TemplateType.PRODUCT_INTRO));
		assertEquals("box", new LayoutChoice(1L).style(TemplateType.INFO));
		assertEquals("outline", new LayoutChoice(1L).style(TemplateType.FASHION_LOOK));
		assertEquals("shadow", new LayoutChoice(1L).style(TemplateType.APP_SHOWCASE));
		assertEquals("box", new LayoutChoice(42L).style(TemplateType.PRODUCT_INTRO));
		assertEquals("box", new LayoutChoice(42L).style(TemplateType.INFO));
		assertEquals("shadow", new LayoutChoice(42L).style(TemplateType.FASHION_LOOK));
		assertEquals("shadow", new LayoutChoice(42L).style(TemplateType.APP_SHOWCASE));
		assertEquals("shadow", new LayoutChoice(9223372036854775807L).style(TemplateType.PRODUCT_INTRO));
		assertEquals("shadow", new LayoutChoice(9223372036854775807L).style(TemplateType.INFO));
		assertEquals("outline", new LayoutChoice(9223372036854775807L).style(TemplateType.FASHION_LOOK));
		assertEquals("shadow", new LayoutChoice(9223372036854775807L).style(TemplateType.APP_SHOWCASE));
	}

	@Test
	void layoutsKeepOriginalValuesWithAndWithoutPhotos() {
		var roles = List.of(CardRole.COVER, CardRole.PROBLEM, CardRole.BENEFIT, CardRole.KNOWLEDGE,
				CardRole.CTA, CardRole.BENEFIT, CardRole.HOW_TO, CardRole.BRIDGE, CardRole.CTA);
		var cards = IntStream.range(0, roles.size())
				.mapToObj(i -> new CardCopy(i + 1, roles.get(i), null, List.of())).toList();
		assertEquals(List.of("fixed", "left", "center", "quote", "fixed", "quote", "left", "quote", "fixed"),
				new LayoutChoice(Long.MIN_VALUE).pick(cards, i -> (0 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "top", "top", "fixed", "top", "top", "top", "fixed"),
				new LayoutChoice(Long.MIN_VALUE).pick(cards, i -> (511 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "center", "top", "fixed", "top", "quote", "top", "fixed"),
				new LayoutChoice(Long.MIN_VALUE).pick(cards, i -> (170 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "top", "center", "fixed", "quote", "top", "quote", "fixed"),
				new LayoutChoice(Long.MIN_VALUE).pick(cards, i -> (84 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "center", "quote", "fixed", "quote", "left", "quote", "fixed"),
				new LayoutChoice(Long.MIN_VALUE).pick(cards, i -> (256 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "center", "left", "fixed", "left", "center", "quote", "fixed"),
				new LayoutChoice(-42L).pick(cards, i -> (0 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "top", "top", "fixed", "top", "top", "top", "fixed"),
				new LayoutChoice(-42L).pick(cards, i -> (511 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "left", "top", "fixed", "top", "left", "top", "fixed"),
				new LayoutChoice(-42L).pick(cards, i -> (170 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "top", "center", "fixed", "left", "top", "left", "fixed"),
				new LayoutChoice(-42L).pick(cards, i -> (84 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "center", "left", "fixed", "left", "center", "quote", "fixed"),
				new LayoutChoice(-42L).pick(cards, i -> (256 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "left", "quote", "fixed", "quote", "left", "center", "fixed"),
				new LayoutChoice(-1L).pick(cards, i -> (0 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "top", "top", "fixed", "top", "top", "top", "fixed"),
				new LayoutChoice(-1L).pick(cards, i -> (511 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "quote", "top", "fixed", "top", "quote", "top", "fixed"),
				new LayoutChoice(-1L).pick(cards, i -> (170 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "top", "left", "fixed", "quote", "top", "left", "fixed"),
				new LayoutChoice(-1L).pick(cards, i -> (84 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "left", "quote", "fixed", "quote", "left", "center", "fixed"),
				new LayoutChoice(-1L).pick(cards, i -> (256 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "center", "quote", "fixed", "quote", "left", "quote", "fixed"),
				new LayoutChoice(0L).pick(cards, i -> (0 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "top", "top", "fixed", "top", "top", "top", "fixed"),
				new LayoutChoice(0L).pick(cards, i -> (511 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "center", "top", "fixed", "top", "quote", "top", "fixed"),
				new LayoutChoice(0L).pick(cards, i -> (170 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "top", "center", "fixed", "quote", "top", "quote", "fixed"),
				new LayoutChoice(0L).pick(cards, i -> (84 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "center", "quote", "fixed", "quote", "left", "quote", "fixed"),
				new LayoutChoice(0L).pick(cards, i -> (256 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "center", "left", "fixed", "quote", "center", "quote", "fixed"),
				new LayoutChoice(1L).pick(cards, i -> (0 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "top", "top", "fixed", "top", "top", "top", "fixed"),
				new LayoutChoice(1L).pick(cards, i -> (511 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "center", "top", "fixed", "top", "quote", "top", "fixed"),
				new LayoutChoice(1L).pick(cards, i -> (170 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "top", "center", "fixed", "left", "top", "center", "fixed"),
				new LayoutChoice(1L).pick(cards, i -> (84 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "left", "center", "left", "fixed", "quote", "center", "quote", "fixed"),
				new LayoutChoice(1L).pick(cards, i -> (256 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "left", "quote", "fixed", "left", "center", "quote", "fixed"),
				new LayoutChoice(42L).pick(cards, i -> (0 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "top", "top", "fixed", "top", "top", "top", "fixed"),
				new LayoutChoice(42L).pick(cards, i -> (511 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "left", "top", "fixed", "top", "left", "top", "fixed"),
				new LayoutChoice(42L).pick(cards, i -> (170 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "top", "left", "fixed", "quote", "top", "center", "fixed"),
				new LayoutChoice(42L).pick(cards, i -> (84 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "left", "quote", "fixed", "left", "center", "quote", "fixed"),
				new LayoutChoice(42L).pick(cards, i -> (256 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "left", "quote", "fixed", "quote", "left", "center", "fixed"),
				new LayoutChoice(9223372036854775807L).pick(cards, i -> (0 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "top", "top", "fixed", "top", "top", "top", "fixed"),
				new LayoutChoice(9223372036854775807L).pick(cards, i -> (511 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "top", "quote", "top", "fixed", "top", "quote", "top", "fixed"),
				new LayoutChoice(9223372036854775807L).pick(cards, i -> (170 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "top", "left", "fixed", "quote", "top", "left", "fixed"),
				new LayoutChoice(9223372036854775807L).pick(cards, i -> (84 & (1 << (i - 1))) != 0));
		assertEquals(List.of("fixed", "quote", "left", "quote", "fixed", "quote", "left", "center", "fixed"),
				new LayoutChoice(9223372036854775807L).pick(cards, i -> (256 & (1 << (i - 1))) != 0));
		assertEquals(List.of(), new LayoutChoice(42L).pick(List.of(), i -> true));
	}

	private static void assertPalette(String input, String bg, String fg, String lightBg, String lightFg) {
		var palette = Palette.forBrand(input);
		assertEquals(new Palette(bg, fg), palette, String.valueOf(input));
		assertEquals(new Palette(lightBg, lightFg), palette.light(), String.valueOf(input));
	}
}
