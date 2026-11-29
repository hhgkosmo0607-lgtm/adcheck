package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.support.Samples;

/**
 * 흐린 띠 없이 꽉 채우고 제품이 크게 잘리지 않게 자르는지 눈으로 본다: 세로로 긴 제품·가로로 넓은 제품·작은 제품·가장자리 제품을
 * 실제 사진(web/public/examples/photos)과 합성 사진으로, 제품 위치를 알 때와 모를 때 나란히 그린다.
 * build/render-out/crop-<경우>-sheet.jpg 한 장에 위부터 [제품 소개형 위치 있음, 위치 없음, 혼합형 위치 있음, 위치 없음].
 * (./gradlew test -Prender)
 */
@Tag("render")
class PhotoCropRenderTest {
	static CardRenderer renderer;
	static final Path OUT = Path.of("build/render-out");
	/** 제품 소개형 예시에서 사진이 들어가는 카드 (표지·제품·장점 둘·사용법) */
	static final List<Integer> INTRO_PHOTO_CARDS = List.of(1, 3, 4, 5, 7);

	@BeforeAll
	static void start() throws Exception {
		renderer = new CardRenderer();
		Files.createDirectories(OUT);
	}

	@AfterAll
	static void stop() {
		renderer.close();
	}

	/** 경우 이름 → 사진과 제품 위치 */
	static Map<String, Shot> shots() throws Exception {
		Path photos = Path.of(System.getProperty("adcheck.repoRoot", ".."), "web/public/examples/photos");
		var shots = new LinkedHashMap<String, Shot>();
		// 실제 사진: 제품 위치는 사진을 보고 잡은 값
		shots.put("real-wide-mugs", new Shot(Files.readAllBytes(photos.resolve("goods-2.jpg")), new PhotoFocus(0.13, 0.31, 0.73, 0.43)));
		shots.put("real-bottom-mug", new Shot(Files.readAllBytes(photos.resolve("goods-3.jpg")), new PhotoFocus(0.27, 0.48, 0.59, 0.39)));
		shots.put("real-bottles-group", new Shot(Files.readAllBytes(photos.resolve("beauty-3.jpg")), new PhotoFocus(0.14, 0.47, 0.76, 0.47)));
		shots.put("real-wide-set", new Shot(Files.readAllBytes(photos.resolve("beauty-2.jpg")), new PhotoFocus(0.15, 0.32, 0.65, 0.54)));
		// 합성 사진: 파란 제품, 네 모서리에 노란 표시 (표시가 다 보이면 제품이 다 보인 것)
		shots.put("synth-tall-bottle", synthetic(1200, 1200, new PhotoFocus(0.42, 0.06, 0.16, 0.88)));
		shots.put("synth-wide-sofa", synthetic(1600, 1000, new PhotoFocus(0.04, 0.34, 0.92, 0.32)));
		shots.put("synth-small", synthetic(1200, 1600, new PhotoFocus(0.64, 0.6, 0.09, 0.08)));
		shots.put("synth-edge-left", synthetic(1600, 1000, new PhotoFocus(0, 0.3, 0.26, 0.42)));
		return shots;
	}

	record Shot(byte[] bytes, PhotoFocus focus) {
	}

	/** 혼합형 장점: 가로로 넓은 사진 + 짧은 글이면 글 칸은 글만큼 줄고, 사진 칸은 키워 자르지 않고 전체 + 위아래 흐린 같은 사진 */
	@Test
	void mixedBenefitWidePhotoFillsWithBlurInsteadOfEmptyPanel() throws Exception {
		var longest = MixedCardHtmlTest.longest();
		var cards = longest.cards().stream().map(c -> c.role() != CardRole.BENEFIT ? c
				: new CardCopy(c.index(), c.role(), c.photoKind(), List.of(
						new SlotCopy("title", "350ml 넉넉한 용량", List.of("fact_01"), false),
						new SlotCopy("body", "아침 커피를 한 번에 가득 담아요", List.of("fact_01"), false)))).toList();
		var copy = new CopyResult(longest.template(), cards, longest.caption(), longest.hashtags());
		Path photos = Path.of(System.getProperty("adcheck.repoRoot", ".."), "web/public/examples/photos");
		var bytes = Files.readAllBytes(photos.resolve("goods-2.jpg"));
		for (boolean known : List.of(true, false)) {
			var photo = new RenderInput.Image(bytes, "image/jpeg", known ? new PhotoFocus(0.13, 0.31, 0.73, 0.43) : null);
			var all = new HashMap<Integer, RenderInput.Image>();
			copy.cards().forEach(c -> all.put(c.index(), photo));
			var out = renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(), all, null, 0, false,
					CardRendererTest.longestExtras()));
			var benefit = image(out.get(1));
			Files.write(OUT.resolve("wide-fill-" + (known ? "focus" : "blind") + ".jpg"), out.get(1));
			// 글 칸이 짧은 글에 맞춰 최소(30%) 가까이 줄어, 사진 칸이 카드 높이의 65% 넘게 내려온다 (예전엔 약 53%에서 멈추고 아래가 빔)
			int panelTop = panelTop(benefit);
			assertThat(panelTop).as("사진 칸 아래 끝").isGreaterThan((int) (benefit.getHeight() * 0.65));
		}
	}

	/** 혼합형 새 순서: 표지 → 특징(소개) → 사진만 → 특징(정보, 글만) → 장면 → 특징(룩북) → 구매. 한 장씩과 모음 그림을 남긴다 */
	@Test
	void mixedCarouselMixesLookbookInfoIntroAndPhotoCards() throws Exception {
		var specs = app.adcheck.ad.domain.MixedFlow.specs(3, true, false, true, null, null);
		var text = java.util.Map.of(CardRole.COVER, new String[] {"아침 커피를 넉넉하게", "하루공방 머그"},
				CardRole.BENEFIT, new String[] {"350ml 넉넉한 용량", "아침 커피를 한 번에 가득"},
				CardRole.SCENE, new String[] {"책상 위 작은 쉼표", "일하다 한 모금"},
				CardRole.CTA, new String[] {"오늘의 머그 고르기", "프로필 링크에서 골라 보세요"});
		var cards = new ArrayList<CardCopy>();
		for (int i = 0; i < specs.size(); i++) {
			var spec = specs.get(i);
			var t = text.getOrDefault(spec.role(), new String[] {"", ""});
			var slots = spec.slots().stream().map(sl -> new SlotCopy(sl.name(), sl.name().equals("title") ? t[0] : t[1], List.of("fact_01"), false)).toList();
			cards.add(new CardCopy(i + 1, spec.role(), spec.photoKind(), slots));
		}
		var copy = new CopyResult(app.adcheck.ad.domain.TemplateType.MIXED, cards, "캡션", List.of("#머그"));
		Path photos = Path.of(System.getProperty("adcheck.repoRoot", ".."), "web/public/examples/photos");
		var all = new HashMap<Integer, RenderInput.Image>();
		String[] files = {"goods-1.jpg", "goods-2.jpg", "goods-3.jpg", "goods-1.jpg", "goods-3.jpg", "goods-2.jpg", "goods-1.jpg"};
		// 실제 서비스처럼 사진마다 제품 위치를 준다 (사진을 올리면 AI가 찾아 저장한다)
		var focus = Map.of("goods-1.jpg", new PhotoFocus(0.13, 0.33, 0.67, 0.43), "goods-2.jpg", new PhotoFocus(0.13, 0.31, 0.73, 0.43),
				"goods-3.jpg", new PhotoFocus(0.27, 0.48, 0.59, 0.39));
		for (var c : cards) if (c.photoKind() != null || c.role() == CardRole.COVER)
			all.put(c.index(), new RenderInput.Image(Files.readAllBytes(photos.resolve(files[c.index() - 1])), "image/jpeg",
					focus.get(files[c.index() - 1])));
		var out = renderer.render(new RenderInput(copy, Samples.brand(), Samples.product(), all, null));
		assertThat(out).hasSize(specs.size());
		save(out, "mixed-carousel");
		ImageIO.write(sheet("mixed-carousel", List.of(out.stream().map(PhotoCropRenderTest::image).toList())), "jpg", OUT.resolve("mixed-carousel-sheet.jpg").toFile());
	}

	/** 아래 글 칸(단색)이 시작하는 높이: 아래에서 위로 올라가며 가로 한 줄이 한 색인 마지막 줄 */
	static int panelTop(BufferedImage img) {
		int base = img.getRGB(10, img.getHeight() - 10), y = img.getHeight() - 10;
		while (y > 0 && sameRow(img, y - 1, base)) y--;
		return y;
	}

	private static boolean sameRow(BufferedImage img, int y, int base) {
		for (int x = 5; x < img.getWidth() - 5; x += 40) {
			int c = img.getRGB(x, y);
			if (Math.abs(((c >> 16) & 255) - ((base >> 16) & 255)) + Math.abs(((c >> 8) & 255) - ((base >> 8) & 255)) + Math.abs((c & 255) - (base & 255)) > 30)
				return false;
		}
		return true;
	}

	@Test
	void productStaysWholeForTallWideSmallAndEdgeProducts() throws Exception {
		var intro = Samples.productIntro();
		var mixed = MixedCardHtmlTest.longest();
		for (var shot : shots().entrySet()) {
			var rows = new ArrayList<List<BufferedImage>>();
			for (boolean known : List.of(true, false)) {
				var photo = new RenderInput.Image(shot.getValue().bytes(), "image/jpeg", known ? shot.getValue().focus() : null);
				var photos = new HashMap<Integer, RenderInput.Image>();
				INTRO_PHOTO_CARDS.forEach(i -> photos.put(i, photo));
				var cards = renderer.render(new RenderInput(intro, Samples.brand(), Samples.product(), photos, null));
				assertThat(cards).hasSize(8);
				save(cards, "crop-" + shot.getKey() + (known ? "-focus" : "-blind"));
				rows.add(INTRO_PHOTO_CARDS.stream().map(i -> image(cards.get(i - 1))).toList());
			}
			for (boolean known : List.of(true, false)) {
				var photo = new RenderInput.Image(shot.getValue().bytes(), "image/jpeg", known ? shot.getValue().focus() : null);
				var all = new HashMap<Integer, RenderInput.Image>();
				mixed.cards().forEach(c -> all.put(c.index(), photo));
				var cards = renderer.render(new RenderInput(mixed, Samples.brand(), Samples.product(), all, null, 0, false,
						CardRendererTest.longestExtras()));
				assertThat(cards).hasSize(6);
				save(cards, "crop-" + shot.getKey() + (known ? "-focus" : "-blind") + "-mixed");
				rows.add(cards.stream().map(PhotoCropRenderTest::image).toList());
			}
			ImageIO.write(sheet(shot.getKey(), rows), "jpg", OUT.resolve("crop-" + shot.getKey() + "-sheet.jpg").toFile());
		}
	}

	static void save(List<byte[]> cards, String name) throws Exception {
		for (int i = 0; i < cards.size(); i++) Files.write(OUT.resolve(name + "-" + (i + 1) + ".jpg"), cards.get(i));
	}

	/** 카드를 줄여 한 장에: 행마다 왼쪽에 이름표 */
	static BufferedImage sheet(String title, List<List<BufferedImage>> rows) {
		int w = 216, h = 270, label = 120;
		var labels = List.of("소개·위치O", "소개·위치X", "혼합·위치O", "혼합·위치X");
		var out = new BufferedImage(label + 6 * w, 40 + rows.size() * h, BufferedImage.TYPE_INT_RGB);
		var g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setColor(Color.WHITE);
		g.fillRect(0, 0, out.getWidth(), out.getHeight());
		g.setColor(Color.BLACK);
		g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
		g.drawString(title, 10, 28);
		g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
		for (int r = 0; r < rows.size(); r++) {
			g.drawString(labels.get(r), 8, 40 + r * h + h / 2);
			for (int c = 0; c < rows.get(r).size(); c++)
				g.drawImage(rows.get(r).get(c), label + c * w, 40 + r * h, w - 4, h - 4, null);
		}
		g.dispose();
		return out;
	}

	static BufferedImage image(byte[] jpeg) {
		try {
			return ImageIO.read(new ByteArrayInputStream(jpeg));
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** 회색 바탕에 파란 제품 상자, 제품 네 모서리에 노란 표시 */
	static Shot synthetic(int w, int h, PhotoFocus focus) throws Exception {
		var img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
		var g = img.createGraphics();
		g.setPaint(new java.awt.GradientPaint(0, 0, new Color(0xD8D2C8), w, h, new Color(0x9A9488)));
		g.fillRect(0, 0, w, h);
		int x = (int) (focus.x() * w), y = (int) (focus.y() * h), fw = (int) (focus.w() * w), fh = (int) (focus.h() * h);
		g.setColor(new Color(0x1E5AE6));
		g.fillRect(x, y, fw, fh);
		g.setColor(new Color(0xFFD400));
		int m = Math.max(12, Math.min(fw, fh) / 8);
		g.fillRect(x, y, m, m);
		g.fillRect(x + fw - m, y, m, m);
		g.fillRect(x, y + fh - m, m, m);
		g.fillRect(x + fw - m, y + fh - m, m, m);
		g.dispose();
		var out = new ByteArrayOutputStream();
		ImageIO.write(img, "jpg", out);
		return new Shot(out.toByteArray(), focus);
	}
}
