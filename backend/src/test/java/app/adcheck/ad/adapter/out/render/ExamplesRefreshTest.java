package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.PhotoKind;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.CopyQuality;
import app.adcheck.ad.domain.check.StyleRules;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.support.Samples;

/** 무료 로컬 사진과 화면의 고정 문구로 예시를 다시 만든다. AI·서버·DB를 쓰지 않는다. */
class ExamplesRefreshTest {
	private static final Path ROOT = Path.of(System.getProperty("adcheck.repoRoot", ".."));
	private static final String STRING = "\"(?:[^\"\\\\]|\\\\.)*\"";

	@Test
	void allWebExampleSeriesPassCurrentCopyQuality() throws Exception {
		var examples = examples();
		assertThat(examples).hasSize(5);
		for (var example : examples) {
			assertThat(example.copies()).hasSize(4);
			for (var entry : example.copies().entrySet()) {
				var text = entry.getValue();
				assertThat(text).hasSize(3);
				var copy = new CopyResult(entry.getKey(), List.of(
						text.get(0).card(1, CardRole.COVER), text.get(1).card(2, CardRole.BENEFIT),
						text.get(2).card(3, CardRole.CTA)), "예시 · 가상 브랜드", List.of());
				example.check(copy);
			}
			example.check(example.renderCopy());
		}
	}

	@Test
	@Tag("examples")
	void refreshGenreExamplesAndShowcase() throws Exception {
		// 모두 그리는 데 성공한 뒤 공개 파일을 덮어쓴다. 실패하면 기존 예시를 유지한다.
		var output = new LinkedHashMap<Path, byte[]>();
		var renderer = new CardRenderer();
		try {
			for (var example : examples()) {
				var copy = example.renderCopy();
				example.check(copy);
				var photos = new LinkedHashMap<Integer, RenderInput.Image>();
				for (var card : copy.cards()) {
					int photo = (card.index() - 1) % 3 + 1;
					photos.put(card.index(), new RenderInput.Image(Files.readAllBytes(ROOT.resolve(
							"web/public" + example.photos().get(photo - 1))), "image/jpeg"));
				}
				// 앱 사진은 서비스 화면이 아닌 사용 환경 사진이다. 기기 틀을 씌우지 않는다.
				var images = renderer.render(new RenderInput(copy, example.brand(), example.product(), photos,
						null, 20261023L, false, new RenderInput.Options(RenderInput.TextLayout.AUTO, false, Set.of())));
				assertThat(images).hasSize(5);
				for (byte[] bytes : images) {
					var image = ImageIO.read(new ByteArrayInputStream(bytes));
					assertThat(image.getWidth()).isEqualTo(1080);
					assertThat(image.getHeight()).isEqualTo(1350);
				}
				for (int i = 0; i < 3; i++) output.put(ROOT.resolve("web/public/examples/" + example.slug()
						+ "/" + (i + 1) + ".jpg"), images.get(i == 2 ? 4 : i));
				var names = showcaseNames(example.slug());
				for (int i = 0; i < names.size(); i++) output.put(ROOT.resolve("web/public/showcase/" + names.get(i)),
						images.get(i == names.size() - 1 ? 4 : i));
			}
		} finally {
			renderer.close();
		}
		assertThat(output).hasSize(30); // 장르 15장 + 쇼케이스 15장
		for (var entry : output.entrySet()) {
			Files.createDirectories(entry.getKey().getParent());
			Files.write(entry.getKey(), entry.getValue());
		}
	}

	private static List<String> showcaseNames(String slug) throws Exception {
		var source = Files.readString(ROOT.resolve("web/src/domain/home/showcase.ts"));
		var matcher = Pattern.compile("/showcase/([^\"]*-" + slug + "-[^\"]*\\.jpg)").matcher(source);
		var names = new ArrayList<String>();
		while (matcher.find()) names.add(matcher.group(1));
		assertThat(names).doesNotHaveDuplicates();
		return List.copyOf(names);
	}

	/** 화면 TypeScript의 단순한 고정값만 읽는다. 형식이 바뀌면 개수 검사에서 멈춘다. */
	private static List<Example> examples() throws Exception {
		var source = Files.readString(ROOT.resolve("web/src/domain/ad-create/ad-example-data.ts"));
		var series = Pattern.compile("(?ms)^  (GOODS|FASHION|BEAUTY|FOOD|APP): \\{(.*?)(?=^  [A-Z]+: \\{|^};)").matcher(source);
		var creative = Files.readString(ROOT.resolve("web/src/domain/ad-create/creative-example-data.ts"));
		var result = new ArrayList<Example>();
		while (series.find()) {
			String slug = series.group(1).toLowerCase(Locale.ROOT), body = series.group(2);
			var copies = new LinkedHashMap<TemplateType, List<Text>>();
			var templates = Pattern.compile("(?s)(PRODUCT_INTRO|FASHION_LOOK|APP_SHOWCASE|INFO): \\[(.*?)\\],").matcher(body);
			while (templates.find()) {
				var cards = new ArrayList<Text>();
				var text = Pattern.compile("title: (" + STRING + "), body: (" + STRING + ")").matcher(templates.group(2));
				while (text.find()) cards.add(new Text(decode(text.group(1)), decode(text.group(2))));
				copies.put(TemplateType.valueOf(templates.group(1)), List.copyOf(cards));
			}
			var lifestyle = Pattern.compile("(?s)  " + series.group(1) + ": \\{.*?lifestyle: \\{(.*?)\\}").matcher(creative);
			assertThat(lifestyle.find()).as(slug + " 생활 장면").isTrue();
			var photos = Pattern.compile("/examples/photos/[a-z]+-[1-3]\\.jpg").matcher(body).results().map(m -> m.group()).toList();
			assertThat(photos).as(slug + " 예시 사진").hasSize(3);
			result.add(new Example(slug, photos, field(body, "brand"), field(body, "product"), field(body, "ink"),
					field(lifestyle.group(1), "title"), Map.copyOf(copies)));
		}
		return List.copyOf(result);
	}

	private static String field(String source, String name) {
		var matcher = Pattern.compile(name + ": (" + STRING + ")").matcher(source);
		assertThat(matcher.find()).as(name).isTrue();
		return decode(matcher.group(1));
	}

	private static String decode(String json) {
		return JsonMapper.builder().build().readValue(json, String.class);
	}

	private record Text(String title, String body) {
		CardCopy card(int index, CardRole role) {
			return new CardCopy(index, role, PhotoKind.PRODUCT, List.of(
					new SlotCopy("title", title, List.of(), false),
					new SlotCopy(role == CardRole.COVER ? "subtitle" : "body", body, List.of(), false)));
		}
	}

	private record Example(String slug, List<String> photos, String name, String productName, String ink, String sceneTitle, Map<TemplateType, List<Text>> copies) {
		AdBrand brand() {
			return new AdBrand(Samples.BRAND_ID, name, "예시", new AdBrand.Tone(true, false, "친근함"),
					AdBrand.Category.GENERAL, List.of(), new AdBrand.Design(ink, null, null));
		}
		AdProduct product() { return new AdProduct(Samples.PRODUCT_ID, Samples.BRAND_ID, productName, null, null); }
		CopyResult renderCopy() {
			var template = switch (slug) {
				case "fashion" -> TemplateType.FASHION_LOOK;
				case "app" -> TemplateType.APP_SHOWCASE;
				default -> TemplateType.MIXED;
			};
			var main = copies.get(template == TemplateType.MIXED ? TemplateType.PRODUCT_INTRO : template);
			var detail = copies.get(TemplateType.INFO).get(1);
			return new CopyResult(template, List.of(main.get(0).card(1, CardRole.COVER),
					main.get(1).card(2, CardRole.BENEFIT), new Text(sceneTitle, "").card(3, CardRole.SCENE),
					detail.card(4, CardRole.BENEFIT), main.get(2).card(5, CardRole.CTA)),
					"예시 · 가상 브랜드 · 무료 실물 사진", List.of());
		}
		void check(CopyResult copy) {
			var ctx = new AdContext(brand(), product(), List.of(), List.of());
			assertThat(CopyQuality.quality(copy, Samples.brief(copy.template()), ctx)).as(slug + " " + copy.template()).isEmpty();
			assertThat(StyleRules.check(copy)).as(slug + " 말투").isEmpty();
		}
	}
}
