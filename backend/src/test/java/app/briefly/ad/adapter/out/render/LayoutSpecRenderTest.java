package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ScreenshotType;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.render.LayoutSpec;
import app.briefly.ad.domain.render.Palette;
import app.briefly.ad.domain.render.PhotoFit;
import app.briefly.ad.domain.render.PhotoShape;
import app.briefly.ad.domain.render.PhotoPlacement;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.support.Samples;
import app.briefly.shared.domain.PhotoFocus;

/**
 * 그린 카드의 실제 크기가 배치 규격(LayoutSpec)과 같은지 잰다: 카드 크기, 띠 높이, 나눈 글 칸 몫, 옆 글 상자 자리.
 * 배치를 고를 때 쓴 값과 그린 값이 따로 바뀌면 실패한다 (./gradlew test -Prender).
 */
@Tag("render")
class LayoutSpecRenderTest {
	static Chromium chromium;
	static String css;

	@BeforeAll
	static void start() throws IOException {
		chromium = new Chromium();
		css = new ClassPathResource("render/card.css").getContentAsString(StandardCharsets.UTF_8);
	}

	@AfterAll
	static void stop() {
		chromium.close();
	}

	@Test
	void lookbookShadeTracksTextAreaBrightness() throws Exception {
		var out = java.nio.file.Path.of("build/render-out");
		java.nio.file.Files.createDirectories(out);
		var dir = java.nio.file.Path.of(System.getProperty("briefly.repoRoot", ".."), "web/public/examples/photos");
		var images = Map.of("bright", Samples.photo(java.awt.Color.WHITE, java.awt.Color.WHITE),
				"dark", Samples.photo(java.awt.Color.BLACK, java.awt.Color.BLACK),
				"example", java.nio.file.Files.readAllBytes(dir.resolve("fashion-1.jpg")));
		try (BrowserContext context = chromium.newContext()) {
			var files = new java.util.HashMap<String, RenderInput.Image>();
			context.route(CardHtml.ORIGIN + "/**", route -> chromium.serve(route, files));
			Page page = context.newPage();
			for (var image : images.entrySet()) for (var placement : List.of(PhotoPlacement.CAPTION, PhotoPlacement.CAPTION_TOP)) {
				files.put("/photo.jpg", new RenderInput.Image(image.getValue(), "image/jpeg"));
				var card = Samples.fashionLook().cards().getFirst().withSlotText("subtitle", "짧은 흰 부제");
				String html = CardHtml.build(css, card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand(null),
						CardHtml.ORIGIN + "/photo.jpg", null, "fixed", TemplateType.FASHION_LOOK, null, placement, RenderInput.Options.DEFAULT, null);
				files.put("/copyq.html", new RenderInput.Image(html.getBytes(StandardCharsets.UTF_8), "text/html"));
				page.navigate(CardHtml.ORIGIN + "/copyq.html");
				page.evaluate(PageScripts.READY); page.evaluate(PageScripts.FIT);
				double shade = ((Number) page.evaluate(PageScripts.CAPTION_CONTRAST)).doubleValue();
				assertThat(shade).isBetween(LayoutSpec.VEIL_BASE, LayoutSpec.VEIL_MAX);
				if (image.getKey().equals("bright")) {
					assertThat(shade).isGreaterThan(LayoutSpec.VEIL_BASE);
					assertThat(new app.briefly.ad.domain.render.Rgb(255,255,255).contrast(new app.briefly.ad.domain.render.Rgb((int)(255*(1-shade)),(int)(255*(1-shade)),(int)(255*(1-shade))))).isGreaterThanOrEqualTo(LayoutSpec.TEXT_CONTRAST);
				}
				if (image.getKey().equals("dark")) assertThat(shade).isEqualTo(LayoutSpec.VEIL_BASE);
				page.screenshot(new Page.ScreenshotOptions().setType(com.microsoft.playwright.options.ScreenshotType.JPEG)
						.setPath(out.resolve("copyq-" + image.getKey() + "-" + placement.name().toLowerCase() + ".jpg")));
			}
		}
	}

	@Test
	void mixedCoverBrandAndBandSpacing() throws Exception {
		var out = java.nio.file.Path.of("build/render-out");
		java.nio.file.Files.createDirectories(out);
		try (BrowserContext context = chromium.newContext()) {
			var files = new java.util.HashMap<String, RenderInput.Image>();
			context.route(CardHtml.ORIGIN + "/**", route -> chromium.serve(route, files));
			Page page = context.newPage();
			for (String name : List.of("bright", "dark", "overlap", "focused-clear", "overlap-long", "low-contrast", "scene-one", "scene-two", "scene-top")) {
				boolean scene = name.startsWith("scene"), overlap = name.startsWith("overlap");
				var color = name.equals("dark") ? java.awt.Color.BLACK : name.equals("low-contrast") ? new java.awt.Color(119,119,119) : java.awt.Color.WHITE;
				var focus = overlap ? new PhotoFocus(0,0,.5,.3) : name.equals("focused-clear") ? new PhotoFocus(.65,.5,.25,.3) : null;
				byte[] photo = overlap ? PhotoCropRenderTest.synthetic(800,1000,focus).bytes() : Samples.photo(color,color);
				files.put("/photo.jpg", new RenderInput.Image(photo, "image/jpeg"));
				var card = new CardCopy(1, scene ? CardRole.SCENE : CardRole.COVER, null, List.of(
						new SlotCopy("title", "매일 가볍게", List.of(), false),
						new SlotCopy(scene ? "body" : "subtitle", name.equals("scene-two") ? "출근길에도 주말에도\n필요한 물건을 함께 담아요" : "일상에 함께하는 가방", List.of(), false)));
				if (name.equals("overlap-long")) card = MixedCardHtmlTest.longest().cards().getFirst();
				var placement = name.equals("scene-top") ? PhotoPlacement.FULL_TOP : scene ? PhotoPlacement.FULL : PhotoPlacement.TOP;
				String html = CardHtml.build(css, card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand("#14243b"),
						CardHtml.ORIGIN + "/photo.jpg", null, "fixed", TemplateType.MIXED, null, placement, RenderInput.Options.DEFAULT, null);
				files.put("/cover-brand.html", new RenderInput.Image(html.getBytes(StandardCharsets.UTF_8), "text/html"));
				page.navigate(CardHtml.ORIGIN + "/cover-brand.html"); page.evaluate(PageScripts.READY); page.evaluate(PageScripts.FIT);
				if (focus != null) {
					var size = (List<?>)page.evaluate(PageScripts.PHOTO_SIZE);
					var shape = new PhotoShape(((Number)size.get(2)).intValue(), ((Number)size.get(3)).intValue(), focus);
					var crop = new PhotoFit(placement,shape).fit(((Number)size.get(0)).doubleValue(), ((Number)size.get(1)).doubleValue());
					page.evaluate(PageScripts.PHOTO_FIT,List.of(crop.cssFit(),crop.cssPosition()));
				}
				Object result = page.evaluate(PageScripts.COVER_BRAND, focus == null ? null : List.of(focus.x(),focus.y(),focus.w(),focus.h()));
				page.evaluate(PageScripts.FIT);
				if (!scene) {
					assertThat(result).isEqualTo(overlap || name.equals("low-contrast") ? "in-band" : "on-photo");
					assertThat(page.locator(".mixed-brand").evaluate("e => getComputedStyle(e).textShadow")).isEqualTo("none");
					if (name.equals("bright")) assertThat(page.locator(".mixed-brand").evaluate("e => getComputedStyle(e).color")).isEqualTo("rgb(20, 36, 59)");
					if (name.equals("dark")) assertThat(page.locator(".mixed-brand").evaluate("e => getComputedStyle(e).color")).isEqualTo("rgb(255, 255, 255)");
				}
				@SuppressWarnings("unchecked")
				var gaps = (List<Number>) page.locator(".mixed-copy").evaluate("""
					e => { const r=e.getBoundingClientRect(), first=e.firstElementChild.getBoundingClientRect(), last=e.lastElementChild.getBoundingClientRect();
					return [first.top-r.top,r.bottom-last.bottom,r.height]; }
					""");
				double before = gaps.get(0).doubleValue(), after = gaps.get(1).doubleValue();
				if (scene) {
					if (placement == PhotoPlacement.FULL_TOP) after -= LayoutSpec.BAND_FADE;
					else before -= LayoutSpec.BAND_FADE;
					assertThat(before).isGreaterThanOrEqualTo(LayoutSpec.BAND_PAD - 1.0);
					assertThat(after).isGreaterThanOrEqualTo(LayoutSpec.BAND_PAD - 1.0);
				}
				assertThat(before).isCloseTo(after, within(2.0));
				if (scene) assertThat(gaps.get(2).doubleValue()).isLessThanOrEqualTo(LayoutSpec.BAND*LayoutSpec.HEIGHT);
				assertThat((List<?>)page.evaluate(PageScripts.OVERFLOW)).isEmpty();
				page.screenshot(new Page.ScreenshotOptions().setType(com.microsoft.playwright.options.ScreenshotType.JPEG)
						.setPath(out.resolve("cover-brand-"+name+".jpg")));
			}
		}
	}

	@Test
	void templatesShareBrandAndCopySpacing() throws Exception {
		Path out = Path.of("build/render-out");
		Files.createDirectories(out);
		try (BrowserContext context = chromium.newContext()) {
			var files = new HashMap<String, RenderInput.Image>();
			context.route(CardHtml.ORIGIN + "/**", route -> chromium.serve(route, files));
			Page page = context.newPage();
			for (var template : List.of(TemplateType.PRODUCT_INTRO, TemplateType.INFO, TemplateType.APP_SHOWCASE,
					TemplateType.FASHION_LOOK, TemplateType.MIXED))
			for (String tone : List.of("bright", "dark", "overlap", "low-contrast"))
			for (var role : List.of(CardRole.COVER, CardRole.BENEFIT, CardRole.SCENE)) {
				var placements = template.captionsPhotos() ? List.of(PhotoPlacement.CAPTION, PhotoPlacement.CAPTION_TOP)
						: role == CardRole.BENEFIT ? (template.usesRoleSlots() ? List.of(PhotoPlacement.TOP) : List.of(PhotoPlacement.TOP, PhotoPlacement.SIDE))
						: List.of(PhotoPlacement.FULL, PhotoPlacement.FULL_TOP, PhotoPlacement.TOP);
				for (var placement : placements) {
					Color color = tone.equals("dark") ? Color.BLACK : tone.equals("low-contrast") ? new Color(119,119,119) : Color.WHITE;
					files.put("/parity.jpg", new RenderInput.Image(Samples.photo(color,color), "image/jpeg"));
					var card = new CardCopy(1, role, null, List.of(
							new SlotCopy("title", "매일 가볍게", List.of(), false),
							new SlotCopy(role == CardRole.COVER ? "subtitle" : "body", "출근길에도 주말에도\n필요한 물건을 함께 담아요", List.of(), false)));
					String html = CardHtml.build(css, card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand("#14243b"),
							CardHtml.ORIGIN + "/parity.jpg", null, "fixed", template, null, placement, RenderInput.Options.DEFAULT, null);
					files.put("/parity.html", new RenderInput.Image(html.getBytes(StandardCharsets.UTF_8), "text/html"));
					page.navigate(CardHtml.ORIGIN + "/parity.html");
					page.evaluate(PageScripts.READY); page.evaluate(PageScripts.FIT);
					Object brand = page.evaluate(PageScripts.COVER_BRAND, tone.equals("overlap") ? List.of(0,0,1,1) : null);
					page.evaluate(PageScripts.FIT); page.evaluate(PageScripts.CAPTION_CONTRAST);
					if (role == CardRole.COVER) {
						assertThat(page.locator(".cover-brand, .mixed-brand").evaluate("e => getComputedStyle(e).textShadow")).isEqualTo("none");
						if (placement != PhotoPlacement.FULL_TOP && !placement.caption()) {
							assertThat(brand).as("%s %s %s", template, tone, placement)
									.isEqualTo(tone.equals("overlap") || tone.equals("low-contrast") ? "in-band" : "on-photo");
						}
					}
					if (placement.split() || placement.fullBleed()) {
						var gaps = (List<?>) page.locator(template.usesRoleSlots() ? ".mixed-copy" : ".panel").evaluate("""
							e => { const r=e.getBoundingClientRect(), a=e.firstElementChild.getBoundingClientRect(), b=e.lastElementChild.getBoundingClientRect();
							return [a.top-r.top,r.bottom-b.bottom,r.height]; }
							""");
						double before = ((Number)gaps.get(0)).doubleValue(), after = ((Number)gaps.get(1)).doubleValue();
						if (placement.fullBleed()) {
							if (placement == PhotoPlacement.FULL_TOP) after -= LayoutSpec.BAND_FADE;
							else before -= LayoutSpec.BAND_FADE;
							assertThat(before).isGreaterThanOrEqualTo(LayoutSpec.BAND_PAD - 1.0);
							assertThat(after).isGreaterThanOrEqualTo(LayoutSpec.BAND_PAD - 1.0);
							assertThat(((Number)gaps.get(2)).doubleValue()).isLessThanOrEqualTo(LayoutSpec.HEIGHT * LayoutSpec.BAND);
						}
						assertThat(before).as("%s %s %s", template, role, placement).isCloseTo(after, within(2.0));
					}
					assertThat((List<?>)page.evaluate(PageScripts.OVERFLOW)).isEmpty();
					page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.JPEG)
							.setPath(out.resolve("parity-"+template.name().toLowerCase()+"-"+tone+"-"+role.name().toLowerCase()+"-"+placement.name().toLowerCase()+".jpg")));
				}
			}
		}
	}

	@Test
	void drawnBoxesMatchLayoutSpec() {
		CardCopy cover = Samples.productIntro().cards().getFirst();
		CardCopy benefit = Samples.productIntro().cards().get(2);
		try (BrowserContext context = chromium.newContext()) {
			context.route(CardHtml.ORIGIN + "/**", route -> chromium.serve(route, Map.of()));
			Page page = context.newPage();

			List<Double> card = measure(page, cover, PhotoPlacement.FULL, ".card");
			assertThat(card.get(2)).isEqualTo(LayoutSpec.WIDTH);
			assertThat(card.get(3)).isEqualTo(LayoutSpec.HEIGHT);
			// 띠: 카드 아래 BAND 몫, 위 띠는 위
			List<Double> band = measure(page, cover, PhotoPlacement.FULL, ".panel");
			assertThat(band.get(3)).isCloseTo(LayoutSpec.BAND * LayoutSpec.HEIGHT, within(0.5));
			assertThat(band.get(1) + band.get(3)).isEqualTo(LayoutSpec.HEIGHT);
			assertThat(measure(page, cover, PhotoPlacement.FULL_TOP, ".panel").get(1)).isZero();
			// 위아래 분할 글 칸은 카드 높이의 TOP_PANEL 몫 안
			double top = measure(page, benefit, PhotoPlacement.TOP, ".panel").get(3) / LayoutSpec.HEIGHT;
			assertThat(top).isBetween(LayoutSpec.TOP_PANEL.min() - 0.001, LayoutSpec.TOP_PANEL.max() + 0.001);
			// 좌우 분할 글 칸은 카드 너비의 SIDE_PANEL 몫 안
			double side = measure(page, benefit, PhotoPlacement.SIDE, ".panel").get(2) / LayoutSpec.WIDTH;
			assertThat(side).isBetween(LayoutSpec.SIDE_PANEL.min() - 0.001, LayoutSpec.SIDE_PANEL.max() + 0.001);
			// 옆 글 상자: 가장자리 여백 안쪽, 상자 너비, 배치가 가림을 보는 쪽(BESIDE_SIDE) 안
			List<Double> box = measure(page, benefit, PhotoPlacement.BESIDE_RIGHT, ".panel");
			assertThat(box.get(2)).isEqualTo(LayoutSpec.BESIDE_BOX);
			assertThat(LayoutSpec.WIDTH - box.get(0) - box.get(2)).isEqualTo(LayoutSpec.GUTTER);
			assertThat(box.get(0) / LayoutSpec.WIDTH).isGreaterThanOrEqualTo(1 - LayoutSpec.BESIDE_SIDE - 0.01);
		}
	}

	@Test
	void mixedBenefitHugsCopyAndWidePhotoDoesNotLeaveEmptyPanel() {
		try (BrowserContext context = chromium.newContext()) {
			context.route(CardHtml.ORIGIN + "/**", route -> chromium.serve(route, Map.of()));
			Page page = context.newPage();
			double shortPanel = mixedPanelHeight(page, "두 줄로\n짧게", new PhotoShape(1200, 1600, null));
			double longPanel = mixedPanelHeight(page, "글".repeat(70), new PhotoShape(1200, 1600, null));
			assertThat(shortPanel / LayoutSpec.HEIGHT).isBetween(LayoutSpec.MIXED_PANEL.min() - 0.001, LayoutSpec.MIXED_PANEL.max() + 0.001);
			assertThat(longPanel).isGreaterThanOrEqualTo(shortPanel);
			// 가로로 넓은 사진도 글 칸은 짧은 글만큼만 (남는 사진 칸은 렌더러가 흐린 같은 사진으로 채운다)
			double widePanel = mixedPanelHeight(page, "두 줄로\n짧게", new PhotoShape(1600, 900, null));
			assertThat(widePanel).isEqualTo(shortPanel, org.assertj.core.data.Offset.offset(1.0));
		}
	}

	private static double mixedPanelHeight(Page page, String body, PhotoShape shape) {
		var card = new CardCopy(2, CardRole.BENEFIT, null, List.of(
				new SlotCopy("title", "가볍게 들어요", List.of(), false), new SlotCopy("body", body, List.of(), false)));
		page.setContent(CardHtml.build(css, card, 1, 6, Samples.brand(), Samples.product(), Palette.forBrand(null),
				"photo.jpg", null, "fixed", TemplateType.MIXED, null, PhotoPlacement.TOP, RenderInput.Options.DEFAULT, null));
		page.evaluate(PageScripts.READY);
		var room = new PhotoFit(PhotoPlacement.TOP, shape).room(TemplateType.MIXED, RenderInput.Options.DEFAULT, CardRole.BENEFIT);
		if (room.limits()) page.evaluate(PageScripts.PHOTO_SHARE, List.of(room.least(), room.most()));
		page.evaluate(PageScripts.FIT);
		assertThat((List<?>) page.evaluate(PageScripts.OVERFLOW)).isEmpty();
		return ((Number) page.evaluate("() => document.querySelector('.mixed-copy').getBoundingClientRect().height")).doubleValue();
	}

	/** [왼쪽, 위, 너비, 높이] (px) */
	private static List<Double> measure(Page page, CardCopy card, PhotoPlacement placement, String selector) {
		String html = CardHtml.build(css, card, 1, 8, Samples.brand(), Samples.product(), Palette.forBrand(null), "photo.jpg",
				null, "fixed", TemplateType.PRODUCT_INTRO, null, placement, RenderInput.Options.DEFAULT, null);
		page.setContent(html);
		Object box = page.evaluate("s => { const r = document.querySelector(s).getBoundingClientRect(); return [r.left, r.top, r.width, r.height]; }",
				selector);
		return ((List<?>) box).stream().map(v -> ((Number) v).doubleValue()).toList();
	}
}
