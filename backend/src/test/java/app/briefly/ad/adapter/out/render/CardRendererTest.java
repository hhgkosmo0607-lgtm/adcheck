package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.render.LayoutChoice;
import app.briefly.ad.domain.render.Palette;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.ad.domain.render.Rgb;
import app.briefly.shared.domain.PhotoFocus;
import app.briefly.support.Samples;
import app.briefly.ad.application.port.RenderException;

/** B 확인: 카피 JSON → 제품 소개형·정보형 카드 4:5 JPEG, 글자 넘침은 실패. (./gradlew test -Prender) */
@Tag("render")
class CardRendererTest {

	static CardRenderer renderer;
	static final Path OUT = Path.of("build/render-out");

	@BeforeAll
	static void start() throws Exception {
		renderer = new CardRenderer();
		Files.createDirectories(OUT);
	}

	@AfterAll
	static void stop() {
		renderer.close();
	}

	@Test
	void photoOnlyRendersLongNamesPortraitLandscapeAppAndCutout() throws Exception {
		var copy = maxLengthCopy(TemplateType.PHOTO_ONLY, 2);
		var portrait = new RenderInput.Image(Samples.screenshot(600, 1800), "image/jpeg");
		var landscape = new RenderInput.Image(Samples.screenshot(1800, 600), "image/jpeg");
		var options = new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, java.util.Set.of(1, 2));
		var input = new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(1, portrait, 2, landscape), null,
				42L, true, options);
		assertJpegs(renderer.render(input), 2, "photo-only-app-cutout");
	}

    @Test
    void mixedSixRolesRenderAtMaximumSlotLengths() throws Exception {
        var copy = MixedCardHtmlTest.longest();
        var photo = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
        var photos = new java.util.HashMap<Integer, RenderInput.Image>();
        copy.cards().forEach(c -> photos.put(c.index(), photo));
        assertJpegs(renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null, 0, false, longestExtras())), 6, "mixed-longest");
        assertJpegs(renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(), null)), 6, "mixed-no-photo");
    }

    /** 혼합형 후기(120자·출처 500자)·혜택(10억 원·조건 300자)을 가장 길게 */
    static RenderInput.Options longestExtras() {
        var extras = new app.briefly.ad.domain.look.AdExtras(
                new app.briefly.ad.domain.look.CreativeEvidence.Review(Samples.PRODUCT_ID, "후".repeat(120), "https://example.com/" + "r".repeat(480), true),
                new app.briefly.ad.domain.look.CreativeEvidence.Offer(Samples.PRODUCT_ID, 1000000000L, 999999999L,
                    java.time.LocalDate.of(2026, 1, 1), java.time.LocalDate.of(2026, 12, 31), "조".repeat(300), "https://example.com", "https://example.com", true));
        return new RenderInput.Options(RenderInput.TextLayout.AUTO, true, java.util.Set.of(), null, extras);
    }

    /** 상세 카드: 6줄·가장 긴 항목(20자)·내용(40자)·제목(18자)이 사진 있음/없음 모두 넘치지 않는다. 실제 같은 짧은 표도 남겨 눈으로 본다 */
    @Test
    void mixedSpecCardFitsSixLongestLinesWithAndWithoutPhoto() throws Exception {
        var longest = new app.briefly.shared.domain.ProductSpecs(java.util.Collections.nCopies(6,
                new app.briefly.shared.domain.ProductSpecs.SpecLine("가".repeat(20), "나".repeat(40))));
        var real = new app.briefly.shared.domain.ProductSpecs(List.of(
                new app.briefly.shared.domain.ProductSpecs.SpecLine("용량", "350ml"),
                new app.briefly.shared.domain.ProductSpecs.SpecLine("무게", "320g"),
                new app.briefly.shared.domain.ProductSpecs.SpecLine("크기", "지름 8.5cm × 높이 9.5cm"),
                new app.briefly.shared.domain.ProductSpecs.SpecLine("소재", "도자기 (무연 유약)"),
                new app.briefly.shared.domain.ProductSpecs.SpecLine("관리", "식기세척기·전자레인지 사용 가능")));
        // 작은 글자로 바꾸기 직전(접힌 줄 합 8줄)의 가장 긴 표: 큰 사진·기본 글자에서도 넘치지 않아야 한다
        var edgeLines = new ArrayList<app.briefly.shared.domain.ProductSpecs.SpecLine>();
        for (int i = 0; i < 6; i++) edgeLines.add(new app.briefly.shared.domain.ProductSpecs.SpecLine("가".repeat(8), "나".repeat(i < 2 ? 34 : 17)));
        var edge = new app.briefly.shared.domain.ProductSpecs(edgeLines);
        assertThat(MixedCardHtml.denseSpecs(edge)).isFalse();
        assertThat(MixedCardHtml.denseSpecs(longest)).isTrue();
        assertThat(MixedCardHtml.denseSpecs(real)).isFalse();
        var photo = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
        for (var c : List.of(Map.entry("longest", longest), Map.entry("edge", edge), Map.entry("real", real))) {
            String title = c.getKey().equals("real") ? "꼼꼼히 살펴보세요" : "글".repeat(18);
            var card = new CardCopy(1, app.briefly.ad.domain.CardRole.SPEC, app.briefly.ad.domain.PhotoKind.DETAIL,
                    List.of(new SlotCopy("title", title, List.of(), false)));
            var copy = new CopyResult(TemplateType.MIXED, List.of(card), "캡션", List.of());
            var options = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, java.util.Set.of(), null, null, c.getValue());
            assertJpegs(renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(1, photo), null, 0, false, options)), 1,
                    "mixed-spec-" + c.getKey() + "-photo");
            assertJpegs(renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(), null, 0, false, options)), 1,
                    "mixed-spec-" + c.getKey() + "-text");
        }
    }

	/**
	 * 실제 사진(웹 예시의 무료 사진)으로 사진 칸·글 칸 나누기를 눈으로 본다: 가로로 넓은 사진·3:4 사진은 위 사진·아래 글,
	 * 세로로 긴 사진(2:3)은 좌우. 표지·생활 장면은 사진을 꽉 채우고 띠 위에 글. 가장 긴 글도 넘치지 않는다 (build/render-out/split-*)
	 */
	@Test
	void photoAndTextSplitWithRealPhotos() throws Exception {
		Path photos = Path.of(System.getProperty("briefly.repoRoot", ".."), "web/public/examples/photos");
		for (var shot : Map.of("wide", "goods-1.jpg", "portrait", "beauty-1.jpg", "tall", "fashion-1.jpg").entrySet()) {
			var photo = new RenderInput.Image(Files.readAllBytes(photos.resolve(shot.getValue())), "image/jpeg");
			var intro = maxLengthCopy(TemplateType.PRODUCT_INTRO, 8);
			assertJpegs(renderer.render(new RenderInput(intro, Samples.brand(), Samples.product(), photosForPhotoCards(intro, photo), null, 3)),
					8, "split-intro-" + shot.getKey());
			var mixed = MixedCardHtmlTest.longest();
			var all = new java.util.HashMap<Integer, RenderInput.Image>();
			mixed.cards().forEach(c -> all.put(c.index(), photo));
			assertJpegs(renderer.render(new RenderInput(mixed, Samples.brand(), Samples.product(), all, null, 0, false, longestExtras())), 6,
					"split-mixed-" + shot.getKey());
		}
		// 실제 같은 짧은 글: 글 칸이 비어 보이지 않는지
		var real = Map.of(1, new RenderInput.Image(Files.readAllBytes(photos.resolve("goods-3.jpg")), "image/jpeg"),
				3, new RenderInput.Image(Files.readAllBytes(photos.resolve("goods-2.jpg")), "image/jpeg"),
				5, new RenderInput.Image(Files.readAllBytes(photos.resolve("goods-1.jpg")), "image/jpeg"),
				7, new RenderInput.Image(Files.readAllBytes(photos.resolve("beauty-3.jpg")), "image/jpeg"));
		assertJpegs(renderer.render(new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), real, null)), 8, "split-real");
	}

	/** 분위기 5개(깔끔·고급·강렬·캐주얼·감성)를 같은 실제 사진·문안으로 그려 비교한다 (build/render-out/style-preset-*) */
	@Test
	void cardStylesWithRealPhotos() throws Exception {
		Path photos = Path.of(System.getProperty("briefly.repoRoot", ".."), "web/public/examples/photos");
		var real = Map.of(1, new RenderInput.Image(Files.readAllBytes(photos.resolve("goods-3.jpg")), "image/jpeg"),
				3, new RenderInput.Image(Files.readAllBytes(photos.resolve("goods-2.jpg")), "image/jpeg"),
				5, new RenderInput.Image(Files.readAllBytes(photos.resolve("goods-1.jpg")), "image/jpeg"),
				7, new RenderInput.Image(Files.readAllBytes(photos.resolve("beauty-3.jpg")), "image/jpeg"));
		for (var style : app.briefly.ad.domain.look.CardStyle.values()) {
			if (style == app.briefly.ad.domain.look.CardStyle.AUTO) continue;
			var options = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, java.util.Set.of(), null, null, null, style);
			assertJpegs(renderer.render(new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), real, null, 0, false, options)), 8,
					"style-preset-" + style.name().toLowerCase());
		}
	}

	/**
	 * 제품 위치(focus)를 준 사진: 가로·3:4·2:3 사진에 파란 제품을 왼쪽·오른쪽·위·아래에 두고 그린다.
	 * 표지·장면은 띠가 제품 반대쪽, 나눈 사진 칸은 제품이 가운데로 와야 한다 (focus-*.jpg를 눈으로 본다).
	 */
	@Test
	void photoCropAndBandFollowProductFocus() throws Exception {
		var intro = Samples.productIntro();
		var mixed = MixedCardHtmlTest.longest();
		for (var size : Map.of("wide", new int[] {1600, 1000}, "portrait", new int[] {1200, 1600}, "tall", new int[] {1000, 1500}).entrySet()) {
			for (var spot : Map.of("left", new PhotoFocus(0.04, 0.35, 0.28, 0.3), "right", new PhotoFocus(0.68, 0.35, 0.28, 0.3),
					"top", new PhotoFocus(0.36, 0.04, 0.28, 0.28), "bottom", new PhotoFocus(0.36, 0.68, 0.28, 0.28)).entrySet()) {
				var photo = new RenderInput.Image(productAt(size.getValue()[0], size.getValue()[1], spot.getValue()), "image/jpeg", spot.getValue());
				String name = "focus-" + size.getKey() + "-" + spot.getKey();
				assertJpegs(renderer.render(new RenderInput(intro, Samples.brand(), Samples.product(), photosForPhotoCards(intro, photo), null)), 8, name);
				var all = new java.util.HashMap<Integer, RenderInput.Image>();
				mixed.cards().forEach(c -> all.put(c.index(), photo));
				assertJpegs(renderer.render(new RenderInput(mixed, Samples.brand(), Samples.product(), all, null, 0, false, longestExtras())), 6,
						name + "-mixed");
			}
		}
		// 제품이 아래쪽인 사진: 위치를 모르면 표지 띠가 제품을 가리고, 알면 띠가 위로 가 제품이 보인다
		var bottom = new PhotoFocus(0.36, 0.68, 0.28, 0.28);
		byte[] bytes = productAt(1200, 1600, bottom);
		var cover = Map.of(1, new RenderInput.Image(bytes, "image/jpeg", bottom));
		var blind = Map.of(1, new RenderInput.Image(bytes, "image/jpeg"));
		int seen = bluePixels(renderer.render(new RenderInput(intro, Samples.brand(), Samples.product(), cover, null)).getFirst());
		int hidden = bluePixels(renderer.render(new RenderInput(intro, Samples.brand(), Samples.product(), blind, null)).getFirst());
		assertThat(seen).isGreaterThan(hidden * 2);
	}

	/** 가짜 사진: 회색 바탕에 파란 제품 상자 (focus 자리) */
	private static byte[] productAt(int w, int h, PhotoFocus focus) throws Exception {
		var img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setPaint(new java.awt.GradientPaint(0, 0, new Color(0xD8D2C8), w, h, new Color(0x9A9488)));
		g.fillRect(0, 0, w, h);
		g.setColor(new Color(0x1E5AE6));
		g.fillRoundRect((int) (focus.x() * w), (int) (focus.y() * h), (int) (focus.w() * w), (int) (focus.h() * h), 60, 60);
		g.dispose();
		var out = new java.io.ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return out.toByteArray();
	}

	private static int bluePixels(byte[] jpeg) throws Exception {
		var img = ImageIO.read(new ByteArrayInputStream(jpeg));
		int n = 0;
		for (int y = 0; y < img.getHeight(); y += 2)
			for (int x = 0; x < img.getWidth(); x += 2) {
				var c = new Color(img.getRGB(x, y));
				if (c.getBlue() > 170 && c.getRed() < 80) n++;
			}
		return n;
	}

	@Test
	void productIntroRendersFourByFiveJpegs() throws Exception {
		var product = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
		var scene = new RenderInput.Image(Samples.photo(new Color(0x9DB4C0), new Color(0x2E4756)), "image/jpeg");
		// 4·6번 카드는 사진이 없으므로 사진 없는 레이아웃이 되어야 한다
		Map<Integer, RenderInput.Image> photos = Map.of(1, product, 3, product, 5, scene, 7, scene);
		var jpegs = renderer.render(new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), photos, null));
		assertJpegs(jpegs, 8, "product");
	}

	/** 가로로 긴 사진을 표지에 넣어도 꽉 채워 잘라내지 않고 사진 전체를 보인다 (남는 자리는 배경색) */
	@Test
	void landscapeCoverPhotoIsShownWhole() throws Exception {
		var wide = new RenderInput.Image(Samples.screenshot(1600, 1000), "image/jpeg");
		var jpegs = renderer.render(new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(1, wide, 3, wide), null));
		assertJpegs(jpegs, 8, "landscape-cover");
	}

	@Test
	void infoRendersFourByFiveJpegs() throws Exception {
		var jpegs = renderer.render(new RenderInput(Samples.info(), Samples.brand(), Samples.product(), Map.of(), null));
		assertJpegs(jpegs, 7, "info");
	}

	@Test
	void photoThatMakesTextOverflowIsDroppedInsteadOfFailing() throws Exception {
		// 정보형 지식 카드(본문 90자)에 사진을 넣으면 글 칸이 좁아져 넘친다 → 그 카드만 사진 없이
		var copy = Samples.info();
		var cards = new ArrayList<>(copy.cards());
		var k = cards.get(1);
		cards.set(1, new CardCopy(k.index(), k.role(), k.photoKind(), List.of(
				new SlotCopy("title", "1. 열은 공기로 빠져요", List.of(), false),
				new SlotCopy("body", "가".repeat(88), List.of(), true))));
		var longCopy = new CopyResult(copy.template(), cards, copy.caption(), copy.hashtags());
		var photo = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
		var jpegs = renderer.render(new RenderInput(longCopy, Samples.brand(), Samples.product(), Map.of(2, photo), null));
		assertJpegs(jpegs, 7, "overflow");
	}

	@Test
	void textOverLimitFails() {
		CopyResult ok = Samples.productIntro();
		var cards = new ArrayList<>(ok.cards());
		CardCopy c = cards.get(3);
		cards.set(3, new CardCopy(c.index(), c.role(), c.photoKind(), List.of(
				new SlotCopy("title", "12시간 보온", List.of(), false),
				new SlotCopy("body", "가".repeat(71), List.of("fact_01"), false))));
		var tooLong = new CopyResult(ok.template(), cards, ok.caption(), ok.hashtags());
		assertThatThrownBy(() -> renderer.render(new RenderInput(tooLong, Samples.brand(), Samples.product(), Map.of(), null)))
				.isInstanceOf(RenderException.class).hasMessageContaining("4번 카드");
	}

	@Test
	void layoutVariantsAreDeterministicAndNeverRepeatInARow() {
		var cards = Samples.productIntro().cards();
		java.util.function.IntPredicate photo = i -> i == 3 || i == 4 || i == 5 || i == 7;
		var a = new LayoutChoice(42L).pick(cards, photo);
		assertThat(new LayoutChoice(42L).pick(cards, photo)).isEqualTo(a);
		assertThat(a.get(0)).isEqualTo("fixed");
		assertThat(a.get(7)).isEqualTo("fixed");
		for (int seed = 0; seed < 200; seed++) {
			var l = new LayoutChoice(seed).pick(cards, photo);
			for (int i = 1; i < l.size() - 1; i++) {
				var options = photo.test(i + 1) ? LayoutChoice.WITH_PHOTO : LayoutChoice.NO_PHOTO;
				// 고를 배치가 하나뿐이면(사진 카드) 연달아 같을 수밖에 없다
				if (options.size() > 1) assertThat(l.get(i)).as("seed %d card %d", seed, i + 1).isNotEqualTo(l.get(i - 1));
				assertThat(options).contains(l.get(i));
			}
		}
		// 광고마다 다른 모양이 나온다 (사진 없는 카드 2장 × 배치 3개라 많아야 9가지)
		var distinct = new java.util.HashSet<List<String>>();
		for (int seed = 0; seed < 30; seed++) distinct.add(new LayoutChoice(seed).pick(cards, photo));
		assertThat(distinct.size()).isGreaterThan(5);
	}

	/** 모든 변형으로 실제로 그려서, 글자가 넘치지 않고 4:5 JPEG가 나오는지 (가장 긴 글자 수) */
	@Test
	void everyLayoutVariantRendersWithMaxLengthText() throws Exception {
		Files.createDirectories(OUT);
		var photo = new RenderInput.Image(Samples.photo(Color.ORANGE, Color.DARK_GRAY), "image/jpeg");
		for (long seed : new long[] { 1, 2, 3, 4, 5, 6 }) {
			var cards = Samples.productIntro().cards();
			Map<Integer, RenderInput.Image> photos = Map.of(3, photo, 4, photo, 5, photo, 7, photo);
			var jpegs = renderer.render(new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), photos, null, seed));
			assertJpegs(jpegs, cards.size(), "variant-" + seed);
		}
	}

	/** 사진 없는 변형(가운데·인용구)을 모든 글 카드에 강제로 적용해 그려 본다 */
	@Test
	void quoteAndCenterVariantsRenderWithoutOverflow() throws Exception {
		Files.createDirectories(OUT);
		var copy = Samples.productIntro();
		for (String layout : List.of("center", "quote", "left")) {
			var layouts = new ArrayList<String>();
			for (var c : copy.cards()) layouts.add(c.index() == 1 || c.index() == 8 ? "fixed" : layout);
			var jpegs = renderer.renderWithLayouts(new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(), null), layouts);
			assertJpegs(jpegs, 8, "text-" + layout);
		}
	}

	/** 모든 카드 틀(장르별 포함)을 가장 긴 글자 수로, 사진이 가능한 카드에는 사진을 넣어 그려 본다 */
	@Test
	void everyTemplateRendersWithMaxLengthTextAndPhotos() throws Exception {
		Files.createDirectories(OUT);
		var photo = new RenderInput.Image(Samples.photo(Color.ORANGE, Color.DARK_GRAY), "image/jpeg");
		for (var template : TemplateType.values())
		for (int count = template.minCards(); count <= TemplateType.MAX_CARDS; count++) {
			var copy = maxLengthCopy(template, count);
			var photos = photosForPhotoCards(copy, photo);
			for (long seed : new long[] { 1, 2 }) {
				var jpegs = renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null, seed));
				assertJpegs(jpegs, copy.cards().size(), "tpl-" + template.name().toLowerCase() + "-" + count + "-" + seed);
			}
		}
	}

	/** 모양별로 최대 길이의 모든 칸을 그린다. 사진을 빼거나 기본 배치로 바꿔 통과할 수 없다. */
	@Test
	void everyPhotoStyleRendersWithMaxLengthText() throws Exception {
		var photo = new RenderInput.Image(Samples.photo(Color.WHITE, Color.DARK_GRAY), "image/jpeg");
		for (String style : List.of("shadow", "box", "outline", "bubble", "quiet")) {
			for (var template : TemplateType.values()) {
				for (boolean spaced : List.of(true, false)) {
					var copy = maxLengthCopy(template, TemplateType.MAX_CARDS);
					if (!spaced) {
						copy = new CopyResult(template, copy.cards().stream().map(c -> new CardCopy(
								c.index(), c.role(), c.photoKind(), c.slots().stream().map(slot -> new SlotCopy(
										slot.name(), "가".repeat(slot.text().length()), slot.factIds(), slot.generalKnowledge())).toList()))
								.toList(), copy.caption(), copy.hashtags());
					}
					// 정보형의 지식 카드처럼 원래 사진 칸이 없는 카드에도 사진을 넣을 수 있다
					Map<Integer, RenderInput.Image> photos = new java.util.HashMap<>();
					for (var card : copy.cards()) photos.put(card.index(), photo);
					// 글 모양은 사진 위에 글을 쓸 때만 붙는다 (사용자가 '사진 위'를 고름)
					var overlay = new RenderInput.Options(RenderInput.TextLayout.OVERLAY, true, java.util.Set.of());
					var jpegs = renderer.renderWithStyle(new RenderInput(copy, Samples.brand(), Samples.product(),
							photos, null, 0, false, overlay), style);
					assertJpegs(jpegs, copy.cards().size(), "style-" + style + "-" + template.name().toLowerCase()
							+ (spaced ? "-spaced" : "-solid"));
				}
			}
		}
	}

	/** 앱 장르: 폰·웹·PC 화면 캡처를 기기 틀에 넣고 글은 아래 칸에. 가장 긴 글자 수와 가장 많은 장수에서도 넘치지 않아야 한다 */
	@Test
	void appScreenshotsRenderInDeviceFrameBelowText() throws Exception {
		Files.createDirectories(OUT);
		var logo = new RenderInput.Image(Samples.photo(Color.WHITE, Color.LIGHT_GRAY), "image/jpeg");
		for (var shot : Map.of("phone", new int[] { 1170, 2532 }, "web", new int[] { 1080, 1350 }, "pc", new int[] { 1600, 1000 })
				.entrySet()) {
			var photo = new RenderInput.Image(Samples.screenshot(shot.getValue()[0], shot.getValue()[1]), "image/jpeg");
			for (int count : new int[] { 7, TemplateType.MAX_CARDS }) {
				var copy = maxLengthCopy(TemplateType.APP_SHOWCASE, count);
				var jpegs = renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(),
						photosForPhotoCards(copy, photo), logo, 1L, true));
				assertJpegs(jpegs, count, "app-" + shot.getKey() + "-" + count);
			}
		}
	}

	/** 모든 칸을 최대 글자 수로 채운 카피 */
	private static CopyResult maxLengthCopy(TemplateType template, int count) {
		var cards = new ArrayList<CardCopy>();
		int n = 1;
		for (var spec : template.cards(count)) {
			var slots = new ArrayList<SlotCopy>();
			for (var ss : spec.slots()) {
				String text = "가나다라마 바사아자차 ".repeat(ss.maxLength() / 6 + 1).substring(0, ss.maxLength());
				slots.add(new SlotCopy(ss.name(), text, List.of("fact_01"), false));
			}
			cards.add(new CardCopy(n++, spec.role(), spec.photoKind(), slots));
		}
		return new CopyResult(template, cards, "캡션", List.of("#태그"));
	}

	/** 사진 칸이 있는 카드마다 같은 사진 */
	private static Map<Integer, RenderInput.Image> photosForPhotoCards(CopyResult copy, RenderInput.Image photo) {
		Map<Integer, RenderInput.Image> photos = new java.util.HashMap<>();
		for (var c : copy.cards()) if (c.photoKind() != null) photos.put(c.index(), photo);
		return photos;
	}

	@Test
	void lowContrastBrandColorIsDarkened() {
		var pair = Palette.forBrand("#FFE66D");
		assertThat(Rgb.parse(pair.background()).contrast(Rgb.parse(pair.foreground()))).isGreaterThanOrEqualTo(Palette.MIN_CONTRAST);
		assertThat(Palette.forBrand("#1F2A44").background()).isEqualTo("#1F2A44");
	}

	@Test
	void lightToneKeepsReadableContrast() {
		for (String c : List.of("#FFE66D", "#5B6B4E", "#1F2A44", "#E63946", "#8ECAE6")) {
			var light = Palette.forBrand(c).light();
			assertThat(Rgb.parse(light.background()).contrast(Rgb.parse(light.foreground()))).as(c)
					.isGreaterThanOrEqualTo(Palette.MIN_CONTRAST);
		}
	}

	private static void assertJpegs(List<byte[]> jpegs, int count, String name) throws Exception {
		assertThat(jpegs).hasSize(count);
		for (int i = 0; i < jpegs.size(); i++) {
			byte[] b = jpegs.get(i);
			assertThat(b[0] & 0xff).isEqualTo(0xFF);
			assertThat(b[1] & 0xff).isEqualTo(0xD8); // JPEG
			var img = ImageIO.read(new ByteArrayInputStream(b));
			assertThat(img.getWidth()).isEqualTo(1080);
			assertThat(img.getHeight()).isEqualTo(1350);
			Files.write(OUT.resolve(name + "-" + (i + 1) + ".jpg"), b);
		}
	}

	/** 배경을 지운 제품 사진(투명 PNG) 흉내: 투명 바탕에 둥근 병 모양 */
	static byte[] cutoutPng() throws Exception {
		var img = new java.awt.image.BufferedImage(600, 900, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		var g = img.createGraphics();
		g.setColor(new Color(0x8A6E55));
		g.fillRoundRect(170, 120, 260, 700, 120, 120);
		g.setColor(new Color(0xE9DCCB));
		g.fillRect(250, 40, 100, 120);
		g.dispose();
		var out = new java.io.ByteArrayOutputStream();
		ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	/** 광고 옵션: 사진과 글 따로·누끼 사진·가격 빼기. 글이 넘치지 않고 4:5로 그려진다 (build/render-out/options-*) */
	@Test
	void adOptionsRender() throws Exception {
		var product = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
		var cut = new RenderInput.Image(cutoutPng(), "image/png");
		Map<Integer, RenderInput.Image> photos = Map.of(1, product, 3, cut, 5, product, 7, product);
		var options = new RenderInput.Options(RenderInput.TextLayout.SEPARATE, false, java.util.Set.of(3));
		var jpegs = renderer.render(new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), photos, null, 0L,
				false, options));
		assertJpegs(jpegs, 8, "options");
	}
}
