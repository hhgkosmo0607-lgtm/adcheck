package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.support.Samples;
import app.adcheck.ad.application.port.RenderException;

/**
 * AI 카드 디자인 그리기: 규칙을 지킨 디자인은 4:5 JPEG로, 규칙을 어긴 디자인은 카드별 고칠 점으로.
 * AI가 직접 쓴 글자·CSS content 글자·빠진 문장·너무 작은 글자·잘림·화면 캡처 위 글을 잡는다. (./gradlew test -Prender)
 */
@Tag("render")
class CardDesignRenderTest {

	static CardRenderer renderer;
	static final Path OUT = Path.of("build/render-out");

	static final String CSS = """
			.wrap{position:absolute;inset:0;background:#1f2a24;color:#fff;}
			.ph{position:absolute;left:0;top:0;width:100%;height:62%;object-fit:cover;}
			.txt{position:absolute;left:72px;right:72px;bottom:96px;}
			h1{font-size:72px;font-weight:800;margin:0 0 24px;line-height:1.2;}
			p{font-size:36px;margin:0;line-height:1.5;}
			.pg{display:block;font-size:24px;margin-bottom:16px;}
			.box{margin-top:32px;font-size:32px;display:flex;flex-direction:column;gap:8px;}
			""";

	@BeforeAll
	static void start() throws Exception {
		renderer = new CardRenderer();
		Files.createDirectories(OUT);
	}

	@AfterAll
	static void stop() {
		renderer.close();
	}

	static Map<Integer, RenderInput.Image> photos() {
		var product = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
		var scene = new RenderInput.Image(Samples.photo(new Color(0x9DB4C0), new Color(0x2E4756)), "image/jpeg");
		return Map.of(1, product, 3, product, 5, scene, 7, scene);
	}

	/** 규칙대로 짠 카드: 사진은 위, 글은 아래. 카드에 있는 칸만 넣고, 구매 안내에는 제품명·가격 */
	static String good(CardCopy card, boolean photo) {
		var h = new StringBuilder("<div class=\"wrap\">");
		if (photo) h.append("<img data-photo class=\"ph\">");
		h.append("<div class=\"txt\"><span data-fill=\"page\" class=\"pg\"></span>");
		card.slots().forEach(s -> h.append(s.name().equals("title") ? "<h1 data-slot=\"title\"></h1>"
				: "<p data-slot=\"" + s.name() + "\"></p>"));
		if (card.role() == CardRole.CTA) {
			h.append("<div class=\"box\"><span data-fill=\"product\"></span><span data-fill=\"price\"></span>"
					+ "<span data-fill=\"link\"></span></div>");
		}
		return h.append("</div></div>").toString();
	}

	static CardDesign design(CopyResult copy, Map<Integer, RenderInput.Image> photos, Function<CardCopy, String> override) {
		var cards = new ArrayList<CardDesign.Card>();
		for (CardCopy c : copy.cards()) {
			String html = override.apply(c);
			cards.add(new CardDesign.Card(c.index(), html != null ? html : good(c, photos.containsKey(c.index()))));
		}
		return new CardDesign("시험", CSS, cards);
	}

	@Test
	void ruleFollowingDesignRendersAndScriptsDoNotRun() throws Exception {
		var copy = Samples.productIntro();
		var photos = photos();
		// 1번 카드에 스크립트·이벤트 속성을 섞어도 지워지고 실행되지 않는다
		var design = design(copy, photos, c -> c.index() == 1
				? good(c, true).replace("<div class=\"wrap\">",
						"<div class=\"wrap\" onclick=\"x()\"><script>document.body.innerHTML='<h1>hack</h1>'</script>")
				: null);
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null), design);
		assertThat(out.problems()).isEmpty();
		assertThat(out.jpegs()).hasSize(8);
		for (int i = 0; i < out.jpegs().size(); i++) {
			var img = ImageIO.read(new ByteArrayInputStream(out.jpegs().get(i)));
			assertThat(img.getWidth()).isEqualTo(1080);
			assertThat(img.getHeight()).isEqualTo(1350);
			Files.write(OUT.resolve("design-%02d.jpg".formatted(i + 1)), out.jpegs().get(i));
		}
	}

	@Test
	void ruleBreakingCardsComeBackWithReasons() {
		var copy = Samples.productIntro();
		var photos = photos();
		String css = CSS + ".card-6 h1::after{content:\"NEW\";}";
		var design = design(copy, photos, c -> switch (c.index()) {
			// AI가 직접 쓴 글자
			case 2 -> good(c, false).replace("</h1>", "</h1><span>BEST</span>");
			// 사진 없는 카드에 사진 자리
			case 4 -> good(c, true);
			// 본문을 빼먹음
			case 5 -> good(c, true).replace("<p data-slot=\"body\"></p>", "");
			// CSS content는 공통 CSS에서 (6번)
			// 너무 작은 글자
			case 7 -> good(c, true).replace("<p data-slot=\"body\"></p>", "<p data-slot=\"body\" style=\"font-size:14px\"></p>");
			// 구매 안내에 가격 자리가 없음 + 높이를 고정해 잘림
			case 8 -> "<div class=\"wrap\"><div class=\"txt\" style=\"height:60px;overflow:hidden\"><h1 data-slot=\"title\"></h1>"
					+ "<p data-slot=\"body\"></p><span data-fill=\"product\"></span></div></div>";
			default -> null;
		});
		design = new CardDesign(design.concept(), css, design.cards());
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null), design);
		assertThat(out.ok()).isFalse();
		assertThat(out.jpegs()).isEmpty();
		assertThat(out.problems()).containsOnlyKeys(2, 4, 5, 6, 7, 8);
		assertThat(out.problems().get(2)).anyMatch(p -> p.contains("직접 쓴 글자") && p.contains("BEST"));
		assertThat(out.problems().get(4)).anyMatch(p -> p.contains("사진") && p.contains("data-photo"));
		assertThat(out.problems().get(5)).anyMatch(p -> p.contains("'body' 칸"));
		assertThat(out.problems().get(6)).anyMatch(p -> p.contains("CSS content"));
		assertThat(out.problems().get(7)).anyMatch(p -> p.contains("너무 작습니다"));
		assertThat(out.problems().get(8)).anyMatch(p -> p.contains("'price' 자리"));
		assertThat(out.problems().get(8)).anyMatch(p -> p.contains("잘립니다") || p.contains("넘칩니다"));
	}

	/** 행간을 좁힌 큰 제목(요즘 많이 쓰는 굵은 타이포)은 글자 획이 상자를 몇 px 넘어도 넘침이 아니다 */
	@Test
	void tightLineHeightHeadlinesAreNotOverflow() {
		var copy = Samples.productIntro();
		var photos = photos();
		var design = design(copy, photos, c -> null);
		design = new CardDesign("시험", CSS + "h1{font-size:96px;font-weight:900;line-height:0.95;letter-spacing:-.05em;}"
				+ ".pg{font-size:120px;line-height:0.8;font-weight:900;}", design.cards());
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null), design);
		assertThat(out.problems()).isEmpty();
	}

	/** 밝은 바탕에 흰 제목·흐린 본문처럼 바탕과 색이 비슷한 글은 걸린다 (사진이 없는 글 카드) */
	@Test
	void textTooCloseToBackgroundIsRejected() {
		var copy = Samples.productIntro();
		var photos = photos();
		var design = design(copy, photos, c -> null);
		design = new CardDesign("시험", CSS + ".wrap{background:#f7f3ef;} h1{color:#ffffff;} p{color:#e2d6cb;}", design.cards());
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null), design);
		assertThat(out.problems()).containsKey(2);
		assertThat(out.problems().get(2)).anyMatch(p -> p.contains("'title' 칸") && p.contains("너무 비슷"));
		assertThat(out.problems().get(2)).anyMatch(p -> p.contains("'body' 칸") && p.contains("너무 비슷"));
	}

	/** 사진을 어둡게 하면(그늘·밝기 낮추기·::after 덮개) 걸리고, 빈 띠(contain)도 걸린다. 구매 안내 카드만 어두운 덮개를 쓸 수 있다 */
	@Test
	void darkenedOrLetterboxedPhotoIsRejectedExceptPurchaseCard() {
		var copy = Samples.productIntro();
		var photo = photos().get(1);
		Map<Integer, RenderInput.Image> photos = Map.of(1, photo, 3, photo, 5, photo, 7, photo, 8, photo);
		String shade = "<div style=\"position:absolute;inset:0;background:linear-gradient(transparent,rgba(0,0,0,.7))\"></div>";
		var design = design(copy, photos, c -> switch (c.index()) {
			case 1, 8 -> good(c, true).replace("<img data-photo class=\"ph\">", "<img data-photo class=\"ph\">" + shade);
			case 3 -> good(c, true).replace("class=\"ph\"", "class=\"ph\" style=\"filter:brightness(.6)\"");
			case 5 -> good(c, true).replace("class=\"ph\"", "class=\"ph\" style=\"object-fit:contain\"");
			case 7 -> good(c, true).replace("<div class=\"wrap\">", "<div class=\"wrap dim\">");
			default -> null;
		});
		design = new CardDesign("시험", CSS + ".dim::after{content:\"\";position:absolute;inset:0;background:rgba(0,0,0,.4);}",
				design.cards());
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null), design);
		assertThat(out.problems()).containsOnlyKeys(1, 3, 5, 7);
		assertThat(out.problems().get(1)).anyMatch(p -> p.contains("그늘·반투명 덮개"));
		assertThat(out.problems().get(3)).anyMatch(p -> p.contains("밝기를 낮췄습니다"));
		assertThat(out.problems().get(5)).anyMatch(p -> p.contains("빈 띠"));
		assertThat(out.problems().get(7)).anyMatch(p -> p.contains("::after"));
	}

	/** 앱 화면 캡처 위에 글을 올리면 걸린다 */
	@Test
	void textOverScreenCaptureIsRejected() {
		var copy = Samples.productIntro();
		var shot = new RenderInput.Image(Samples.screenshot(1170, 2532), "image/jpeg");
		Map<Integer, RenderInput.Image> photos = Map.of(1, shot);
		var design = design(copy, photos, c -> c.index() == 1
				? "<div class=\"wrap\"><img data-photo style=\"position:absolute;inset:0;width:100%;height:100%;object-fit:contain\">"
						+ "<div class=\"txt\"><h1 data-slot=\"title\"></h1><p data-slot=\"subtitle\"></p></div></div>"
				: null);
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null, 0L, true), design);
		assertThat(out.problems()).containsOnlyKeys(1);
		assertThat(out.problems().get(1)).anyMatch(p -> p.contains("사진(화면 캡처) 위"));
	}

	/** 디자인에 카드가 빠져 있으면 그 카드 번호로 알려 준다 */
	@Test
	void missingCardIsReported() {
		var copy = Samples.productIntro();
		var full = design(copy, Map.of(), c -> null);
		var partial = new CardDesign("시험", CSS, full.cards().subList(0, 7));
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(), null), partial);
		assertThat(out.problems()).containsOnlyKeys(8);
		assertThat(List.copyOf(out.problems().get(8))).anyMatch(p -> p.contains("디자인이 없습니다"));
	}

	/** 광고 옵션 '사진과 글 따로'면 사진 위의 글이 걸리고, 가격을 빼면 price 자리를 쓸 수 없고 없어도 된다 */
	@Test
	void separateLayoutAndNoPriceAreChecked() {
		var copy = Samples.productIntro();
		var photos = photos();
		var options = new RenderInput.Options(RenderInput.TextLayout.SEPARATE, false, java.util.Set.of());
		var design = design(copy, photos, c -> switch (c.index()) {
			// 사진을 카드 전체에 깔고 글을 그 위에
			case 1 -> "<div class=\"wrap\"><img data-photo style=\"position:absolute;inset:0;width:100%;height:100%;object-fit:cover\">"
					+ "<div class=\"txt\"><h1 data-slot=\"title\"></h1><p data-slot=\"subtitle\"></p></div></div>";
			// 가격을 뺐는데 price 자리를 넣음
			case 8 -> good(c, false);
			// 사진 칸(위)과 글 칸(아래)을 나눔: 통과해야 한다
			default -> c.index() == 3
					? "<div class=\"wrap\"><img data-photo style=\"position:absolute;left:0;top:0;width:100%;height:600px;object-fit:cover\">"
							+ "<div class=\"txt\"><h1 data-slot=\"title\"></h1><p data-slot=\"body\"></p></div></div>"
					: null;
		});
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null, 0L, false,
				options), design);
		assertThat(out.problems()).containsOnlyKeys(1, 8);
		assertThat(out.problems().get(1)).anyMatch(p -> p.contains("사진(화면 캡처) 위"));
		assertThat(out.problems().get(8)).anyMatch(p -> p.contains("'price'은(는) 이 카드에서 쓸 수 없는 자리"));
		// 가격 없이 제품명만 넣은 구매 안내는 통과
		var noPrice = design(copy, photos, c -> c.index() == 8
				? "<div class=\"wrap\"><div class=\"txt\"><h1 data-slot=\"title\"></h1><p data-slot=\"body\"></p>"
						+ "<span data-fill=\"product\" style=\"display:block;font-size:32px\"></span></div></div>"
				: null);
		var cta = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null, 0L, false,
				options), noPrice);
		assertThat(cta.problems()).doesNotContainKey(8);
	}

	/** 사진 카드는 사진을 크게: 카드의 60%보다 작게 넣으면 걸린다. 배경 이미지(var(--photo))로 카드 전체에 깔면 통과 */
	@Test
	void smallPhotoIsRejectedAndFullBackgroundPhotoPasses() {
		var copy = Samples.productIntro();
		var photos = photos();
		var design = design(copy, photos, c -> switch (c.index()) {
			case 1 -> "<div class=\"wrap\"><img data-photo style=\"position:absolute;left:300px;top:100px;width:480px;height:600px;object-fit:cover\">"
					+ "<div class=\"txt\"><h1 data-slot=\"title\"></h1><p data-slot=\"subtitle\"></p></div></div>";
			case 3 -> "<div class=\"wrap\" style=\"background-image:var(--photo);background-size:cover\">"
					+ "<div class=\"txt\" style=\"text-shadow:0 2px 12px rgba(0,0,0,.6)\"><h1 data-slot=\"title\"></h1><p data-slot=\"body\"></p></div></div>";
			default -> null;
		});
		var out = renderer.renderDesigned(new RenderInput(copy, Samples.brand(), Samples.product(), photos, null), design);
		assertThat(out.problems()).containsOnlyKeys(1);
		assertThat(out.problems().get(1)).anyMatch(p -> p.contains("사진이 카드의") && p.contains("60% 이상"));
	}
}
