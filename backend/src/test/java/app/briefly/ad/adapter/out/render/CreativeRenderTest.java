package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import app.briefly.ad.domain.look.CreativeChoice;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.support.Samples;

/** 실제 AI 없이 기본 렌더러의 위·아래 배치와 사진 보존을 확인한다. */
@Tag("render")
class CreativeRenderTest {
	@ParameterizedTest @EnumSource(CreativeChoice.Layout.class)
	void selectedLayoutIsPainted(CreativeChoice.Layout layout) throws Exception {
		var choice = new CreativeChoice("choice-v1", CreativeChoice.Direction.FEATURE, Set.of(CreativeChoice.Preference.BIG_PHOTO), layout);
		var photo = new RenderInput.Image(Samples.photo(Color.BLUE, Color.BLUE), "image/jpeg");
		var in = new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(1, photo), null, 1L, false,
				new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, Set.of(), choice));
		try (var renderer = new ClosingRenderer()) {
			byte[] jpeg = renderer.value.render(in).getFirst();
			var img = ImageIO.read(new ByteArrayInputStream(jpeg));
			assertThat(img.getWidth()).isEqualTo(1080);
			assertThat(img.getHeight()).isEqualTo(1350);
			Color pixel = new Color(img.getRGB(540, layout == CreativeChoice.Layout.PHOTO_FIRST ? 270 : 1100));
			assertThat(pixel.getBlue()).isGreaterThan(pixel.getRed() + 50);
			Path out = Path.of("build/render-out/creative-" + layout + ".jpg");
			Files.createDirectories(out.getParent()); Files.write(out, jpeg);
		}
	}
	@ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {"cover", "contain"})
	void aiDesignChecksSelectedPhotoPreservation(String fit) {
		var choice = new CreativeChoice("choice-v1", CreativeChoice.Direction.PHOTO, Set.of(CreativeChoice.Preference.BIG_PHOTO), CreativeChoice.Layout.PHOTO_FIRST);
		var photo = new RenderInput.Image(Samples.photo(Color.BLUE, Color.BLUE), "image/jpeg");
		var in = new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(1, photo), null, 1L, false,
				new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, Set.of(), choice));
		String html = "<img data-photo style='position:absolute;top:0;left:0;width:1080px;height:945px;object-fit:" + fit + "'>"
				+ "<h1 data-slot='title' style='position:absolute;top:970px;left:60px;width:960px;margin:0;font-size:54px;color:black'></h1>"
				+ "<p data-slot='subtitle' style='position:absolute;top:1100px;left:60px;width:960px;margin:0;font-size:36px;color:black'></p>";
		try (var renderer = new ClosingRenderer()) {
			var design = new app.briefly.ad.domain.render.CardDesign("검사용 디자인", "", java.util.List.of(new app.briefly.ad.domain.render.CardDesign.Card(1, html)));
			var result = renderer.value.renderDesigned(in, design);
			// 사진 칸도 빈 띠 없이 꽉 채운다 (화면 캡처·누끼만 통째로)
			if (fit.equals("contain")) assertThat(result.problems().get(1)).anyMatch(message -> message.contains("object-fit: cover"));
			else assertThat(result.problems()).doesNotContainKey(1);
		}
	}

	@ParameterizedTest
	@org.junit.jupiter.params.provider.MethodSource("newRoleLayouts")
	void newRolesFitLongestEvidence(CardRole role, CreativeChoice.Layout layout) throws Exception {
		var first = Samples.PRODUCT_ID;
		var second = new java.util.UUID(0, 2);
		var date = java.time.LocalDate.of(2026, 10, 19);
		var direction = switch (role) {
			case QUOTE -> CreativeChoice.Direction.REVIEW;
			case TERMS -> CreativeChoice.Direction.OFFER;
			default -> CreativeChoice.Direction.COMPARISON;
		};
		var evidence = switch (direction) {
			case REVIEW -> new app.briefly.ad.domain.look.CreativeEvidence(null,
					new app.briefly.ad.domain.look.CreativeEvidence.Review(first, "가".repeat(CreativeChoice.REVIEW_QUOTE_MAX), "https://example.com/review", true), null);
			case OFFER -> new app.briefly.ad.domain.look.CreativeEvidence(null, null,
					new app.briefly.ad.domain.look.CreativeEvidence.Offer(first, 1_000_000_000L, 999_999_999L, date, date.plusDays(1), "조건 없음", "https://example.com/offer", "https://example.com/buy", true));
			default -> new app.briefly.ad.domain.look.CreativeEvidence(
					new app.briefly.ad.domain.look.CreativeEvidence.Comparison("가".repeat(CreativeChoice.COMPARISON_CRITERION_MAX), "나".repeat(CreativeChoice.COMPARISON_UNIT_MAX), date,
							java.util.List.of(new app.briefly.ad.domain.look.CreativeEvidence.Item(first, "p1_fact_01"), new app.briefly.ad.domain.look.CreativeEvidence.Item(second, "p2_fact_01")), true), null, null);
		};
		var choice = new CreativeChoice("choice-v2", direction, Set.of(CreativeChoice.Preference.BIG_PHOTO), layout, evidence);
		var subject = direction == CreativeChoice.Direction.COMPARISON
				? new app.briefly.ad.domain.AdSubject(app.briefly.ad.domain.AdSubject.Mode.PRODUCTS, null, null, java.util.List.of(first, second), java.util.List.of()) : null;
		var template = app.briefly.ad.domain.TemplateType.PRODUCT_INTRO;
		var specs = app.briefly.ad.domain.CardFlow.apply(subject == null ? template.cards(6) : subject.specs(template, 6), choice, subject);
		String body = switch (role) {
			case QUOTE -> evidence.review().quote();
			case TERMS -> String.join(" / ", evidence.offer().requiredText(true).subList(0, 3));
			case CRITERION -> String.join(" / ", evidence.comparison().requiredText());
			default -> "가".repeat(specs.stream().filter(c -> c.role() == role).findFirst().orElseThrow().slot("body").maxLength());
		};
		var cards = java.util.stream.IntStream.range(0, specs.size()).mapToObj(i -> {
			var spec = specs.get(i);
			return new CardCopy(i + 1, spec.role(), spec.photoKind(), spec.slots().stream().map(slot ->
					new app.briefly.ad.domain.SlotCopy(slot.name(), spec.role() == role
							? (slot.name().equals("body") ? body : "가".repeat(slot.maxLength())) : "시험용", java.util.List.of(), false)).toList());
		}).toList();
		var copy = new app.briefly.ad.domain.CopyResult(template, cards, "시험용", java.util.List.of(), java.util.List.of(), subject);
		var photo = new RenderInput.Image(Samples.photo(Color.BLUE, Color.BLUE), "image/jpeg");
		var photos = new java.util.LinkedHashMap<Integer, RenderInput.Image>();
		for (var card : cards) if (card.photoKind() != null) photos.put(card.index(), photo);
		var in = new RenderInput(copy, Samples.brand(), Samples.product(), photos, null, 1L, false,
				new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, Set.of(), choice));
		try (var renderer = new ClosingRenderer()) {
			var images = renderer.value.render(in);
			assertThat(images).hasSize(cards.size());
			for (int i = 0; i < cards.size(); i++) {
				var image = ImageIO.read(new ByteArrayInputStream(images.get(i)));
				assertThat(image.getWidth()).isEqualTo(1080);
				assertThat(image.getHeight()).isEqualTo(1350);
				if (cards.get(i).role() == role) {
					Path out = Path.of("build/render-out/longest-" + role + "-" + layout + "-" + (i + 1) + ".jpg");
					Files.createDirectories(out.getParent()); Files.write(out, images.get(i));
				}
			}
		}
	}

	static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> newRoleLayouts() {
		return java.util.stream.Stream.of(CardRole.QUOTE, CardRole.CRITERION, CardRole.COMPARE, CardRole.TERMS)
				.flatMap(role -> java.util.Arrays.stream(CreativeChoice.Layout.values()).map(layout -> org.junit.jupiter.params.provider.Arguments.of(role, layout)));
	}

	private static final class ClosingRenderer implements AutoCloseable {
		final CardRenderer value = new CardRenderer();
		public void close() { value.close(); }
	}
}
