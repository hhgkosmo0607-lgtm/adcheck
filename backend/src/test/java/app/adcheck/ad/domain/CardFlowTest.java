package app.adcheck.ad.domain;

import static org.assertj.core.api.Assertions.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.look.CreativeEvidence;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.context.CreativeMaterials;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.support.Samples;
import tools.jackson.databind.json.JsonMapper;

class CardFlowTest {
	static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000002");
	static CreativeChoice choice(String version, CreativeChoice.Direction direction) {
		var date = LocalDate.of(2026, 10, 19);
		CreativeEvidence evidence = switch (direction) {
			case COMPARISON -> new CreativeEvidence(new CreativeEvidence.Comparison("[시험용] 기준", "[시험용] 단위", date,
					List.of(new CreativeEvidence.Item(Samples.PRODUCT_ID, "p1_fact_01"), new CreativeEvidence.Item(SECOND, "p2_fact_01")), true), null, null);
			case REVIEW -> new CreativeEvidence(null, new CreativeEvidence.Review(Samples.PRODUCT_ID, "[시험용] 실제 원문", "https://example.com/test", true), null);
			case OFFER -> new CreativeEvidence(null, null, new CreativeEvidence.Offer(Samples.PRODUCT_ID, 30000L, 20000L, date, date.plusDays(1), "[시험용] 조건", "https://example.com/test", "https://example.com/buy", true));
			default -> null;
		};
		return new CreativeChoice(version, direction, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, evidence);
	}
	static Brief brief(CreativeChoice choice, int count, AdSubject subject) {
		return Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.PRODUCT_INTRO,
				"[시험용] 핵심", null, List.of(), null, null, List.of(),
				new Look(null,null,null,null,null,null,null,choice), Genre.GOODS, count, subject);
	}
	static AdSubject subject() { return new AdSubject(AdSubject.Mode.PRODUCTS, null, null, List.of(Samples.PRODUCT_ID, SECOND), List.of()); }

	@ParameterizedTest @EnumSource(CreativeChoice.Direction.class)
	void sixCardsHaveDirectionSpecificRolesAndPhotos(CreativeChoice.Direction direction) {
		var brief = brief(choice("choice-v2", direction), 6, direction == CreativeChoice.Direction.COMPARISON ? subject() : null);
		String roles = switch (direction) {
			case PHOTO -> "COVER PRODUCT BENEFIT BENEFIT BENEFIT CTA";
			case FEATURE -> "COVER BENEFIT BENEFIT BENEFIT PRODUCT CTA";
			case LIFESTYLE -> "COVER BENEFIT BENEFIT BENEFIT HOW_TO CTA";
			case COMPARISON -> "COVER CRITERION COMPARE COMPARE BRIDGE CTA";
			case REVIEW -> "COVER QUOTE BENEFIT BENEFIT BENEFIT CTA";
			case OFFER -> "COVER TERMS BENEFIT BENEFIT BENEFIT CTA";
		};
		String photos = switch (direction) {
			case PHOTO -> "PRODUCT SCENE DETAIL SCENE DETAIL null";
			case FEATURE -> "PRODUCT DETAIL DETAIL DETAIL PRODUCT null";
			case LIFESTYLE -> "SCENE SCENE SCENE SCENE SCENE null";
			case COMPARISON -> "PRODUCT null PRODUCT PRODUCT PRODUCT null";
			case REVIEW -> "PRODUCT null SCENE SCENE SCENE null";
			case OFFER -> "PRODUCT PRODUCT PRODUCT PRODUCT PRODUCT null";
		};
		assertThat(brief.specs().stream().map(c -> c.role().name()).toList()).containsExactly(roles.split(" "));
		assertThat(brief.specs().stream().map(c -> String.valueOf(c.photoKind())).toList()).containsExactly(photos.split(" "));
		assertThat(new CopyResult(brief.template(), cards(brief), "", List.of(), List.of(), brief.subject()).specs(brief.look().creativeChoice())).isEqualTo(brief.specs());
	}
	@ParameterizedTest @EnumSource(CreativeChoice.Direction.class)
	void boundariesAndLegacySpecs(CreativeChoice.Direction direction) {
		for (int count = 2; count <= 10; count++) {
			int n = count;
			var subject = direction == CreativeChoice.Direction.COMPARISON ? subject() : null;
			if (n < (subject == null ? 3 : 5)) {
				assertThatThrownBy(() -> brief(choice("choice-v2", direction), n, subject)).isInstanceOf(IllegalArgumentException.class);
				continue;
			}
			assertThat(brief(choice("choice-v2", direction), n, subject).specs()).hasSize(n);
			var base = subject == null ? TemplateType.PRODUCT_INTRO.cards(n) : subject.specs(TemplateType.PRODUCT_INTRO, n);
			assertThat(brief(choice("choice-v1", direction), n, subject).specs()).isEqualTo(base);
			assertThat(brief(null, n, subject).specs()).isEqualTo(base);
		}
	}
	@Test void comparisonKeepsProductOrderAcrossAllSupportedProductCounts() {
		for (int products = 2; products <= 8; products++) {
			var ids = java.util.stream.IntStream.range(0, products).mapToObj(i -> new UUID(0, i + 1)).toList();
			var subject = new AdSubject(AdSubject.Mode.PRODUCTS, null, null, ids, List.of());
			for (int count = 3; count <= 10; count++) {
				int n = count;
				if (n < products + 3) {
					assertThatThrownBy(() -> brief(choice("choice-v2", CreativeChoice.Direction.COMPARISON), n, subject)).isInstanceOf(IllegalArgumentException.class);
					continue;
				}
				var specs = brief(choice("choice-v2", CreativeChoice.Direction.COMPARISON), n, subject).specs();
				var owners = java.util.stream.IntStream.range(0, n).filter(i -> specs.get(i).role() == CardRole.COMPARE).map(i -> subject.productIndex(i + 1, n)).boxed().toList();
				assertThat(owners).containsExactlyElementsOf(java.util.stream.IntStream.range(0, products).boxed().toList());
			}
		}
	}
	static List<CardCopy> cards(Brief brief) {
		return java.util.stream.IntStream.range(0, brief.specs().size()).mapToObj(i -> {
			var spec = brief.specs().get(i);
			return new CardCopy(i + 1, spec.role(), spec.photoKind(), spec.slots().stream().map(s -> new SlotCopy(s.name(), "[시험용] 글", s.claim() ? List.of("fact_01") : List.of(), false)).toList());
		}).toList();
	}
	@ParameterizedTest @EnumSource(value=CreativeChoice.Direction.class, names={"COMPARISON", "REVIEW", "OFFER"})
	void mandatoryTextHasCardAndSlotRepairLocations(CreativeChoice.Direction direction) {
		var b = brief(choice("choice-v2", direction), 6, direction == CreativeChoice.Direction.COMPARISON ? subject() : null);
		var copy = new CopyResult(b.template(), cards(b), String.join(" / ", CreativeMaterials.requiredCaption(b.look().creativeChoice())), List.of(), List.of(), b.subject());
		var material = CreativeMaterials.material(b.look().creativeChoice()).orElseThrow();
		assertThat(material.validate(copy, b)).isNotEmpty().allMatch(p -> p.card() > 0 && "body".equals(p.slot()));
		String body = direction == CreativeChoice.Direction.REVIEW ? b.look().creativeChoice().evidence().review().quote()
				: direction == CreativeChoice.Direction.OFFER ? String.join(" / ", b.look().creativeChoice().evidence().offer().requiredText(true).subList(0, 3))
				: "[시험용] 기준 / [시험용] 단위";
		var fixed = copy.cards().stream().map(c -> c.role() == CardRole.QUOTE || c.role() == CardRole.TERMS || c.role() == CardRole.CRITERION
				? c.withSlot(new SlotCopy("body", body, List.of("fact_01"), false))
				: c.role() == CardRole.COMPARE ? c.withSlot(new SlotCopy("body", "[시험용] 대조", List.of(b.subject().prefix(b.subject().productIndex(c.index(), 6)) + "fact_01"), false)) : c).toList();
		assertThat(material.validate(copy.withCards(fixed), b)).isEmpty();
		// 캡션에만 원문·가격·기준이 있어도 카드 누락은 실패한다.
		assertThat(material.validate(copy, b)).isNotEmpty();
	}
	@Test void featureFactsCannotRepeatAcrossBenefitCards() {
		var b = brief(choice("choice-v2", CreativeChoice.Direction.FEATURE), 6, null);
		var copy = new CopyResult(b.template(), cards(b), "[시험용] 캡션", List.of());
		assertThat(CopyValidator.validate(copy, b, Samples.ctx())).anyMatch(p -> p.card() == 3 && "body".equals(p.slot()) && p.reason().contains("다른 장점"));
		var fixed = copy.withCards(copy.cards().stream().map(c -> c.role() == CardRole.BENEFIT
				? c.withSlot(new SlotCopy("body", "[시험용] 특징", List.of("fact_0" + c.index()), false)) : c).toList());
		assertThat(CardFlow.validate(fixed, b.look().creativeChoice())).isEmpty();
	}
	@ParameterizedTest @EnumSource(CreativeChoice.Direction.class)
	void fallbackPhotosFollowV2SpecsAndComparisonProducts(CreativeChoice.Direction direction) {
		var b = brief(choice("choice-v2", direction), 6, direction == CreativeChoice.Direction.COMPARISON ? subject() : null);
		var copy = new CopyResult(b.template(), cards(b), "[시험용]", List.of(), List.of(), b.subject());
		var photos = new java.util.ArrayList<app.adcheck.ad.application.photo.PhotoPlanner.Photo>();
		for (var product : List.of(Samples.PRODUCT_ID, SECOND)) {
			for (var kind : app.adcheck.ad.domain.context.AdPhoto.Kind.values()) {
				if (kind == app.adcheck.ad.domain.context.AdPhoto.Kind.LOGO) continue;
				var asset = new app.adcheck.ad.domain.context.AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, product, kind, "[시험용]", "image/jpeg", "[시험용].jpg");
				photos.add(new app.adcheck.ad.application.photo.PhotoPlanner.Photo(asset, new byte[0]));
			}
		}
		var plan = new app.adcheck.ad.application.photo.PhotoPlanner((c,p) -> null).plan(copy, photos, app.adcheck.shared.domain.PhotoUse.AUTO, b.look().creativeChoice());
		assertThat(plan.cards().keySet()).containsExactlyInAnyOrderElementsOf(
				java.util.stream.IntStream.range(0, b.specs().size()).filter(i -> b.specs().get(i).photoKind() != null).map(i -> i + 1).boxed().toList());
		var all = new app.adcheck.ad.application.photo.PhotoPlanner((c,p) -> null).plan(copy, photos, app.adcheck.shared.domain.PhotoUse.ALL, b.look().creativeChoice());
		assertThat(all.cards().keySet()).containsExactlyInAnyOrderElementsOf(plan.cards().keySet());
		for (var entry : plan.cards().entrySet()) {
			var asset = photos.stream().map(app.adcheck.ad.application.photo.PhotoPlanner.Photo::asset).filter(a -> a.id().equals(entry.getValue())).findFirst().orElseThrow();
			// 표지는 종류와 상관없이 맨 앞 사진 (사용자 결정 10/21)
			if (b.subject() == null && entry.getKey() == 1) assertThat(asset).isEqualTo(photos.getFirst().asset());
			else if (b.subject() == null) assertThat(asset.kind().name()).isEqualTo(b.specs().get(entry.getKey() - 1).photoKind().name());
			else {
				int owner = b.subject().productIndex(entry.getKey(), 6);
				if (owner >= 0) assertThat(asset.productId()).isEqualTo(b.subject().productIds().get(owner));
			}
		}
	}

	@Test void comparisonCountIsRejectedBeforeSavingDraft() {
		var photo = new app.adcheck.ad.domain.context.AdPhoto(UUID.randomUUID(),Samples.BRAND_ID,Samples.PRODUCT_ID,app.adcheck.ad.domain.context.AdPhoto.Kind.PRODUCT,"[시험용]","image/jpeg","[시험용].jpg");
		var second = new app.adcheck.ad.domain.context.AdProduct(SECOND,Samples.BRAND_ID,"[시험용] 둘째",null,null);
		var ctx = new app.adcheck.ad.domain.context.AdContext(Samples.brand(),Samples.product(),List.of(
				new app.adcheck.ad.domain.context.AdFact(Samples.PRODUCT_ID,"p1_fact_01","[시험용] 첫 사실","[시험용] 근거"),
				new app.adcheck.ad.domain.context.AdFact(SECOND,"p2_fact_01","[시험용] 둘째 사실","[시험용] 근거")),List.of(photo),List.of(Samples.product(),second));
		for (String version : List.of("choice-v1","choice-v2")) {
			var look = new Look(null,null,null,null,null,null,null,choice(version,CreativeChoice.Direction.COMPARISON));
			var assembly = new app.adcheck.ad.domain.brief.BriefAssembly(null,"",Goal.PURCHASE,TemplateType.PRODUCT_INTRO,null,null,null,look,Genre.GOODS,4,Samples.BRAND_ID,subject());
			if (version.equals("choice-v2")) assertThatThrownBy(() -> assembly.subjectDraft(ctx, java.time.LocalDate.of(2026, 10, 22)))
					.isInstanceOf(app.adcheck.shared.domain.error.BadRequestException.class).hasMessageContaining("5~10장");
			else assertThat(assembly.subjectDraft(ctx, java.time.LocalDate.of(2026, 10, 22)).cardCount()).isEqualTo(4);
		}
	}

	@Test void genreSlotLimitsAndMandatoryMaterialArePreserved() {
		String quote = "[시험용]" + "가".repeat(CreativeChoice.REVIEW_QUOTE_MAX - 5);
		var evidence = new CreativeEvidence(null, new CreativeEvidence.Review(Samples.PRODUCT_ID,quote,"https://example.com/test",true),null);
		var choice = new CreativeChoice("choice-v2",CreativeChoice.Direction.REVIEW,Set.of(CreativeChoice.Preference.FLOW),CreativeChoice.Layout.COPY_FIRST,evidence);
		for (var template : TemplateType.values()) {
			if (!template.writesCardCopy()) continue;
			var base = template.cards(6);
			var specs = CardFlow.apply(base,choice,null);
			assertThat(specs.getFirst().slots()).isEqualTo(base.getFirst().slots());
			assertThat(specs.getLast()).isEqualTo(base.getLast());
			assertThat(specs.get(1).slot("title")).isEqualTo(base.get(1).slot("title"));
			assertThat(specs.get(1).slot("body").maxLength()).isGreaterThanOrEqualTo(quote.length());
			assertThat(specs.get(2).slot("body").maxLength()).isEqualTo(base.get(2).slot("body").maxLength());
			assertThat(specs.get(2).allowGeneralKnowledge()).isEqualTo(base.get(2).allowGeneralKnowledge());
		}
	}

	@Test void storedLegacyJsonRestoresSameSpecsAndV2IsDefault() {
		var mapper = JsonMapper.builder().build();
		var old = brief(choice("choice-v1", CreativeChoice.Direction.PHOTO), 6, null);
		var restored = mapper.readValue(mapper.writeValueAsString(old), Brief.class);
		assertThat(restored.specs()).isEqualTo(old.template().cards(6));
		assertThat(new CreativeChoice(null, CreativeChoice.Direction.PHOTO, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST).version()).isEqualTo("choice-v2");
	}
}
