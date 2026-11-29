package app.adcheck.ad.domain.context;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import app.adcheck.ad.domain.*;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.shared.domain.*;
import app.adcheck.ad.domain.look.*;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.support.Samples;
import org.junit.jupiter.api.Test;

class CreativeMaterialsTest {
	final LocalDate today = LocalDate.of(2026, 10, 19);
	CreativeChoice choice(CreativeChoice.Direction direction, CreativeEvidence e) {
		return new CreativeChoice("choice-v1", direction, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, e);
	}
	CreativeEvidence.Offer offer(LocalDate end) {
		return new CreativeEvidence.Offer(Samples.PRODUCT_ID, 30000L, 20000L, today, end, "회원 쿠폰 적용, 1인 1개", "https://example.com/event", "https://example.com/buy", true);
	}
	Brief brief(CreativeChoice c) {
		var b = Samples.brief(TemplateType.PRODUCT_INTRO);
		return Samples.createBrief(b.brandId(), b.productId(), b.goal(), b.template(), b.keyMessage(), b.keyFactId(), b.evidence(), b.target(), b.tone(), b.notes(), new Look(null,null,null,null,null,null,null,c), b.genre(), b.cardCount());
	}
	@Test void missingAndMismatchedEvidenceIsRejected() {
		for (var d : List.of(CreativeChoice.Direction.COMPARISON, CreativeChoice.Direction.REVIEW, CreativeChoice.Direction.OFFER))
			assertThatThrownBy(() -> CreativeMaterials.apply(Samples.ctx(), choice(d, null), null, today)).isInstanceOf(app.adcheck.shared.domain.error.BadRequestException.class);
	}
	@Test void directionMustMatchEveryMaterialKind() {
		var review = new CreativeEvidence.Review(Samples.PRODUCT_ID, "실제 후기", "https://example.com/review", true);
		var comparison = new CreativeEvidence.Comparison("무게", "g", today, List.of(
				new CreativeEvidence.Item(Samples.PRODUCT_ID, "p1_fact_01"), new CreativeEvidence.Item(UUID.randomUUID(), "p2_fact_01")), true);
		var materials = List.of(new CreativeEvidence(comparison, null, null), new CreativeEvidence(null, review, null), new CreativeEvidence(null, null, offer(today)));
		for (var direction : CreativeChoice.Direction.values()) for (var evidence : materials) {
			boolean matches = direction == CreativeChoice.Direction.COMPARISON && evidence.comparison() != null
					|| direction == CreativeChoice.Direction.REVIEW && evidence.review() != null
					|| direction == CreativeChoice.Direction.OFFER && evidence.offer() != null;
			if (matches) assertThat(CreativeMaterials.material(choice(direction, evidence))).isPresent();
			else assertThatThrownBy(() -> CreativeMaterials.material(choice(direction, evidence))).isInstanceOf(BadRequestException.class);
		}
	}

	@Test void reviewBecomesFactAndRequiresExactQuoteAndSourceInCaption() {
		var review = new CreativeEvidence.Review(Samples.PRODUCT_ID, "손잡이를 잡기 편했어요", "https://example.com/review", true);
		var c = choice(CreativeChoice.Direction.REVIEW, new CreativeEvidence(null, review, null));
		var ctx = CreativeMaterials.apply(Samples.ctx(), c, null, today);
		assertThat(ctx.fact("creative_review").orElseThrow().evidence()).contains("외부 검증 안 함");
		assertThat(CopyValidator.validate(Samples.productIntro(), brief(c), ctx)).extracting(p -> p.ruleLabel()).contains("광고 자료 필수 표시");
		var old = Samples.productIntro();
		var copy = new CopyResult(old.template(), old.cards(), review.quote() + "\n출처: " + review.sourceUrl(), old.hashtags());
		assertThat(CopyValidator.validate(copy, brief(c), ctx)).isEmpty();
		var other = new CreativeEvidence.Review(UUID.randomUUID(), review.quote(), review.sourceUrl(), true);
		assertThatThrownBy(() -> CreativeMaterials.apply(Samples.ctx(), choice(CreativeChoice.Direction.REVIEW, new CreativeEvidence(null, other, null)), null, today)).hasMessageContaining("해당 제품");
	}
	@Test void offerUsesAdSpecificPriceAndRejectsExpiredRegeneration() {
		var c = choice(CreativeChoice.Direction.OFFER, new CreativeEvidence(null, null, offer(today)));
		var original = Samples.ctx();
		var ctx = CreativeMaterials.applyForNew(original, c, null, today);
		assertThat(ctx.product().price()).isEqualTo("20000원");
		assertThat(ctx.products().getFirst()).isEqualTo(ctx.product());
		assertThat(original.product().price()).isNotEqualTo("20000원");
		assertThat(ctx.fact("creative_offer").orElseThrow().content()).contains("회원 쿠폰", "30000", "한국 시간");
		assertThatThrownBy(() -> CreativeMaterials.applyForNew(original, c, null, today.plusDays(1))).hasMessageContaining("이미 끝난");
		var old = Samples.productIntro();
		var copy = new CopyResult(old.template(), old.cards(), String.join(" / ", offer(today).requiredText()), old.hashtags());
		assertThat(CopyValidator.validate(copy, brief(c), ctx)).isEmpty();
		var missingTerms = new CopyResult(old.template(), old.cards(), copy.caption().replace("회원 쿠폰 적용, 1인 1개", ""), old.hashtags());
		assertThat(CopyValidator.validate(missingTerms, brief(c), ctx)).extracting(p -> p.ruleLabel()).contains("광고 자료 필수 표시");
	}
	@Test void expiredOfferStillAppliesToExistingAdButProductMustMatch() {
		var c = choice(CreativeChoice.Direction.OFFER, new CreativeEvidence(null, null, offer(today)));
		var ctx = CreativeMaterials.apply(Samples.ctx(), c, null, today.plusDays(1));
		assertThat(ctx.product().price()).isEqualTo("20000원");
		assertThat(ctx.fact("creative_offer").orElseThrow().content()).contains("회원 쿠폰");
		assertThat(offer(today).endedBy(today)).isFalse();
		assertThat(offer(today).endedBy(today.plusDays(1))).isTrue();
		var other = new AdProduct(UUID.randomUUID(), Samples.BRAND_ID, "다른 제품", null, null);
		var wrong = new AdContext(ctx.brand(), other, ctx.facts(), ctx.assets(), List.of(other));
		assertThatThrownBy(() -> CreativeMaterials.apply(wrong, c, null, today.plusDays(1))).hasMessageContaining("해당 제품");
	}
	@Test void comparisonChecksCurrentProductOrderEvidenceAndDate() {
		var second = new AdProduct(UUID.randomUUID(), Samples.BRAND_ID, "두 번째", null, null);
		var subject = new AdSubject(AdSubject.Mode.PRODUCTS, null, null, List.of(Samples.PRODUCT_ID, second.id()), List.of());
		var ctx = new AdContext(Samples.brand(), null, List.of(new AdFact(null, "p1_fact_01", "무게 280g", "실측"), new AdFact(null, "p2_fact_01", "무게 300g", "실측")), List.of(), List.of(Samples.product(), second));
		var items = List.of(new CreativeEvidence.Item(Samples.PRODUCT_ID, "p1_fact_01"), new CreativeEvidence.Item(second.id(), "p2_fact_01"));
		var c = choice(CreativeChoice.Direction.COMPARISON, new CreativeEvidence(new CreativeEvidence.Comparison("무게", "g, 뚜껑 포함", today, items, true), null, null));
		assertThat(CreativeMaterials.apply(ctx, c, subject, today)).isEqualTo(ctx);
		var brief = Samples.createBrief(Samples.BRAND_ID, null, Goal.PURCHASE, TemplateType.INFO, "무게", "p1_fact_01", List.of("p1_fact_01"), null, null, List.of(), new Look(null,null,null,null,null,null,null,c), Genre.GOODS, 4, subject);
		var cards = java.util.stream.IntStream.range(0, brief.specs().size()).mapToObj(n -> {
			var spec = brief.specs().get(n);
			return new CardCopy(n + 1, spec.role(), spec.photoKind(), spec.slots().stream().map(slot ->
					new SlotCopy(slot.name(), "확인한 내용", slot.claim() ? List.of("p" + n + "_fact_01") : List.of(), false)).toList());
		}).toList();
		var copy = new CopyResult(TemplateType.INFO, cards, "무게 / g, 뚜껑 포함 / 2026-10-19", List.of());
		assertThat(CopyValidator.validate(copy, brief, ctx)).isEmpty();
		var wrong = new java.util.ArrayList<>(cards);
		wrong.set(2, new CardCopy(3, CardRole.BENEFIT, PhotoKind.PRODUCT, List.of(new SlotCopy("title", "확인한 내용", List.of(), false), new SlotCopy("body", "무게를 확인해요", List.of("p1_fact_01"), false))));
		assertThat(CopyValidator.validate(new CopyResult(copy.template(), wrong, copy.caption(), List.of()), brief, ctx)).extracting(p -> p.ruleLabel()).contains("제품 구분", "비교 특징 누락");
		assertThatThrownBy(() -> CreativeMaterials.apply(ctx, c, subject, today.minusDays(1))).hasMessageContaining("기준일");
		var stale = new AdContext(ctx.brand(), null, List.of(new AdFact(null, "p1_fact_01", "무게280g", null), ctx.facts().get(1)), List.of(), ctx.products());
		assertThatThrownBy(() -> CreativeMaterials.apply(stale, c, subject, today)).hasMessageContaining("근거");
		var wrongOrder = new AdContext(ctx.brand(), null, ctx.facts(), List.of(), List.of(second, Samples.product()));
		assertThatThrownBy(() -> CreativeMaterials.apply(wrongOrder, c, subject, today)).hasMessageContaining("제품");
	}
	@Test void topicCannotUseProductOnlyDirections() {
		var subject = new AdSubject(AdSubject.Mode.TOPIC, "주제", "자료", List.of(), List.of());
		assertThatThrownBy(() -> CreativeMaterials.apply(Samples.ctx(), choice(CreativeChoice.Direction.OFFER, new CreativeEvidence(null, null, offer(today))), subject, today)).hasMessageContaining("제품 소개");
	}
	@Test void offerCaptionCardAndFactsShareVersionedPrices() {
		var evidence = new CreativeEvidence(null, null, offer(today));
		for (var version : List.of("choice-v1", "choice-v2")) {
			boolean v2 = version.equals("choice-v2");
			var c = new CreativeChoice(version, CreativeChoice.Direction.OFFER, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, evidence);
			var required = CreativeMaterials.requiredCaption(c);
			assertThat(required).contains(v2 ? "정상가 30,000원" : "정상가 30000원", v2 ? "혜택가 20,000원" : "혜택가 20000원");
			var ctx = CreativeMaterials.apply(Samples.ctx(), c, null, today);
			assertThat(ctx.fact("creative_offer").orElseThrow().content()).isEqualTo(String.join(" / ", required));
			var b = brief(c);
			var cards = b.specs().stream().map(spec -> new CardCopy(b.specs().indexOf(spec) + 1, spec.role(), spec.photoKind(),
					List.of(new SlotCopy("body", String.join(" / ", required.subList(0, 3)), List.of("creative_offer"), false)))).toList();
			var copy = new CopyResult(b.template(), cards, String.join(" / ", required), List.of());
			var material = CreativeMaterials.material(c).orElseThrow();
			assertThat(material.validate(copy, b)).isEmpty();
			String wrong = copy.caption().replace(required.getFirst(), v2 ? "정상가 30000원" : "정상가 30,000원");
			assertThat(material.validate(new CopyResult(b.template(), cards, wrong, List.of()), b)).anyMatch(p -> "caption".equals(p.slot()));
			if (v2) {
				var wrongCards = cards.stream().map(card -> card.role() == CardRole.TERMS ? card.withSlot(new SlotCopy("body", "정상가 30000원 / 혜택가 20000원", List.of("creative_offer"), false)) : card).toList();
				assertThat(material.validate(copy.withCards(wrongCards), b)).anyMatch(p -> "body".equals(p.slot()));
			}
		}
		assertThat(new CreativeEvidence.Offer(Samples.PRODUCT_ID, 1_000_000_000L, 0L, today, today, "조건 없음", "https://example.com/source", "https://example.com/buy", true).requiredText(true))
				.contains("정상가 1,000,000,000원", "혜택가 0원");
	}

}
