package app.adcheck.ad.domain.brief;

import tools.jackson.databind.json.JsonMapper;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CardAdjustment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.ad.domain.CardCount;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.shared.domain.PhotoUse;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.support.Samples;

class BriefAssemblyTest {
	private final AdContext ctx = Samples.ctx();

	private BriefAssembly input(Genre genre, TemplateType template, Integer count, String key, Look look, AdSubject subject) {
		return new BriefAssembly(Samples.PRODUCT_ID, "  추가 요청  ", null, template, key, "  대상  ", "  말투  ",
				look, genre, count, Samples.BRAND_ID, subject);
	}

	private BriefDraft product(BriefAssembly in, AdContext context) {
		return in.productDraft(null, context.product(), context, java.time.LocalDate.of(2026, 10, 22));
	}

	private AdSubject topic() {
		return new AdSubject(AdSubject.Mode.TOPIC, "  정리하는 법  ", "정리 자료", List.of(), List.of());
	}

	private AdSubject group() {
		return new AdSubject(AdSubject.Mode.PRODUCTS, null, null, List.of(Samples.PRODUCT_ID, UUID.randomUUID()), List.of());
	}

	private AdContext groupContext(AdSubject subject, List<AdFact> facts) {
		return new AdContext(ctx.brand(), ctx.product(), facts, List.of(), List.of(ctx.product(),
				new AdProduct(subject.productIds().get(1), Samples.BRAND_ID, "두 번째 제품", null, null)));
	}

	private AdFact fact(String code, String evidence) {
		return new AdFact(UUID.randomUUID(), code, code + " 설명", evidence);
	}

	@Test
	void tooManySelectedCardsAreReducedWithAnExplanation() {
		var photos = java.util.stream.IntStream.range(0, 10).mapToObj(i -> new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.PRODUCT, "p", "image/jpeg", "p")).toList();
		var context = new AdContext(ctx.brand(), ctx.product(), ctx.facts(), photos);
		var draft = product(input(Genre.GOODS, TemplateType.PRODUCT_INTRO, 9, null, null, null), context);
		assertThat(draft.cardCount()).isEqualTo(6);
		assertThat(draft.adjustment()).isEqualTo(new CardAdjustment(9, 3, 6));
		var builder = draft.toBuilder();
		builder.goal = Goal.PURCHASE;
		builder.keyMessage = "특징";
		builder.evidence.add("fact_01");
		// 참고 문장을 고쳐도 값에서 안내를 만든다. DB 읽기와 사본·완성도 값을 보존한다.
		builder.notes.clear();
		var mapper = JsonMapper.builder().build();
		var saved = mapper.readValue(mapper.writeValueAsString(builder.build()), BriefDraft.class);
		var brief = saved.toBuilder().build().toBrief();
		assertThat(CardCount.notices(brief)).singleElement().extracting(CopyNotice::message)
				.isEqualTo("장점이 3개라 카드를 6장으로 만들었어요");
		assertThat(brief.withDroppedFacts(List.of("fact_02")).adjustment()).isEqualTo(draft.adjustment());
		assertThat(draft.notes()).contains("장점이 3개라 카드를 6장으로 만들었어요");
	}

	@Test
	void oldBriefWithOnlyAnAdjustmentSentenceDoesNotCreateANotice() {
		var mapper = JsonMapper.builder().build();
		var draft = mapper.readValue("{\"notes\":[\"장점이 3개라 카드를 6장으로 만들었어요\"]}", BriefDraft.class);
		assertThat(draft.adjustment()).isNull();
		var builder = draft.toBuilder();
		builder.brandId = Samples.BRAND_ID;
		builder.productId = Samples.PRODUCT_ID;
		builder.goal = Goal.PURCHASE;
		builder.template = TemplateType.PRODUCT_INTRO;
		builder.keyMessage = "특징";
		builder.evidence.add("fact_01");
		assertThat(CardCount.notices(builder.build().toBrief())).isEmpty();
	}

	@Test
	void photoOnlyCountsPhotosAndOverridesLayoutAndPhotoUse() {
		for (int n : new int[] { 1, 2, 10, 12 }) {
			var photos = java.util.stream.IntStream.range(0, n).mapToObj(i -> new AdPhoto(UUID.randomUUID(),
					Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.DETAIL, "photo", "image/jpeg", "photo")).toList();
			var context = new AdContext(ctx.brand(), ctx.product(), ctx.facts(), photos);
			var picked = new Look(null, null, null, PhotoUse.AUTO, app.adcheck.shared.domain.TextLayout.SEPARATE, true, true);
			var in = input(Genre.APP, TemplateType.PHOTO_ONLY, 99, null, picked, null);
			if (n == 1) {
				assertThatThrownBy(() -> product(in, context)).isInstanceOf(BadRequestException.class)
						.hasMessage("사진만 구성은 사진이 2장 이상 필요해요");
			} else {
				var draft = product(in, context);
				assertThat(draft.cardCount()).isEqualTo(Math.min(n, 10));
				assertThat(draft.look().photoUse()).isEqualTo(PhotoUse.ALL);
				assertThat(draft.look().textLayout()).isNull();
				assertThat(draft.look().cutout()).isTrue();
				var single = new AdSubject(AdSubject.Mode.PRODUCTS, null, null, List.of(Samples.PRODUCT_ID), List.of());
				assertThat(input(Genre.APP, TemplateType.PHOTO_ONLY, 99, null, picked, single).subjectDraft(context, java.time.LocalDate.of(2026, 10, 22)).cardCount())
						.isEqualTo(Math.min(n, 10));
			}
		}
	}

	@Test
	void photoOnlyRejectsExampleTopicAndMultipleProductsBeforeOtherChecks() {
		var choice = new CreativeChoice("choice-v1", CreativeChoice.Direction.PHOTO,
				Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.PHOTO_FIRST);
		var look = new Look(null, null, null, null, null, null, null, choice);
		assertThatThrownBy(() -> input(null, TemplateType.PHOTO_ONLY, null, null, look, null)
				.validateCreative(ctx, java.time.LocalDate.now())).hasMessageContaining("예시 선택을 해제");
		for (var subject : List.of(topic(), group())) {
			assertThatThrownBy(() -> input(null, TemplateType.PHOTO_ONLY, null, null, null, subject).subjectDraft(ctx, java.time.LocalDate.of(2026, 10, 22)))
					.isInstanceOf(BadRequestException.class).hasMessageContaining("제품 하나");
		}
	}

	@Test
	void singleProductUsesFirstProvenFactUnlessUserPickedOne() {
		var automatic = input(null, null, null, null, null, null);
		var facts = List.of(fact("unproven", null), fact("first", "근거"), fact("second", "근거"));
		assertThat(automatic.singleProductKey(facts)).isEqualTo("first");
		assertThat(automatic.singleProductKey(List.of(fact("unproven", null)))).isNull();
		assertThat(input(null, null, null, "chosen", null, null).singleProductKey(List.of())).isEqualTo("chosen");
	}

	@Test
	void missingProductBrandAndSubjectKeepTheirErrors() {
		var noProduct = new BriefAssembly(null, null, null, null, null, null, null, null, null, null, null, null);
		assertThatThrownBy(noProduct::requireProduct).hasMessage("제품을 고르거나 주제를 적어주세요");
		assertThatThrownBy(noProduct::validateSubject).hasMessage("브랜드를 골라주세요");
		var in = input(null, null, null, null, null, group());
		assertThatThrownBy(() -> in.validateProductBrand(new AdProduct(UUID.randomUUID(), UUID.randomUUID(), "제품", null, null)))
				.hasMessage("이 브랜드의 제품이 아닙니다");
		var invalid = new AdSubject(AdSubject.Mode.TOPIC, "", "", List.of(), List.of());
		assertThatThrownBy(() -> input(null, null, null, null, null, invalid).validateSubject())
				.hasMessage("주제(200자 이내)와 꼭 넣을 내용·자료(3000자 이내)를 적어주세요");
	}

	@Test
	void topicPhotoGrowthIsCappedAndExplicitCountWins() {
		var photos = new ArrayList<AdPhoto>();
		for (int i = 0; i < 15; i++) photos.add(new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, null,
				AdPhoto.Kind.PRODUCT, "photo", "image/jpeg", "photo"));
		var context = new AdContext(ctx.brand(), null, List.of(), photos);
		var all = new Look(null, null, null, PhotoUse.ALL, null, null, null);
		assertThat(input(null, null, null, null, all, topic()).subjectDraft(context, java.time.LocalDate.of(2026, 10, 22)).cardCount()).isEqualTo(10);
		assertThat(input(null, null, 4, null, all, topic()).subjectDraft(context, java.time.LocalDate.of(2026, 10, 22)).cardCount()).isEqualTo(4);
	}

	@Test
	void rememberedGenreDoesNotChooseTemplateOrGoalForLegacyProductInput() {
		var p = new AdProduct(Samples.PRODUCT_ID, Samples.BRAND_ID, "제품", null, null, null, "FASHION");
		var context = new AdContext(ctx.brand(), p, ctx.facts(), List.of());
		var draft = product(input(null, null, null, null, null, null), context);
		assertThat(draft.genre()).isEqualTo(Genre.FASHION);
		assertThat(draft.template()).isNull();
		assertThat(draft.goal()).isNull();
		assertThat(draft.cardCount()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "UNKNOWN"})
	void unknownRememberedGenreFallsBackToGoods(String name) {
		var p = new AdProduct(Samples.PRODUCT_ID, Samples.BRAND_ID, "제품", null, null, null, name);
		assertThat(product(input(null, null, null, null, null, null),
				new AdContext(ctx.brand(), p, ctx.facts(), List.of())).genre()).isEqualTo(Genre.GOODS);
	}

	@Test
	void chosenGenreOverridesRememberedValueAndSelectsItsTemplate() {
		var draft = product(input(Genre.FASHION, null, null, "fact_01", null, null), ctx);
		assertThat(draft.genre()).isEqualTo(Genre.FASHION);
		assertThat(draft.template()).isEqualTo(TemplateType.MIXED);
		assertThat(draft.cardCount()).isEqualTo(CardCount.forMixed((int) ctx.facts().stream().filter(AdFact::hasEvidence).count(), false, false, null).value());
		assertThat(draft.keyMessage()).isEqualTo("보온 12시간");
	}

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "새 대상"})
    void subjectUsesAnyoneForEmptyTargetAndKeepsExplicitTarget(String target) {
        var day = java.time.LocalDate.of(2026, 10, 23);
        for (var subject : List.of(topic(), group())) {
            var context = subject.mode() == AdSubject.Mode.TOPIC
                    ? new AdContext(ctx.brand(), null, List.of(fact("topic_01", "주제")), List.of())
                    : groupContext(subject, List.of(fact("p1_fact_01", "근거"), fact("p2_fact_01", "근거")));
            var in = new BriefAssembly(null, "", Goal.PURCHASE, TemplateType.INFO, null, target, null,
                    Look.NONE, Genre.GOODS, null, Samples.BRAND_ID, subject);
            var draft = BriefResolver.resolve(in.subjectDraft(context, day), context, day);
            assertThat(draft.target()).isEqualTo(target.isBlank() ? "특정 대상 없음 — 이 제품을 살 만한 누구나" : target);
        }
    }

    @Test
    void omittedTargetInLegacyRequestsStillUsesStoredDefault() {
        var day = java.time.LocalDate.of(2026, 10, 23);
        var context = ctx.withProductTarget("기존 제품 대상");
        var in = new BriefAssembly(Samples.PRODUCT_ID, "", Goal.PURCHASE, TemplateType.PRODUCT_INTRO,
                "fact_01", null, null, Look.NONE, Genre.GOODS, null, Samples.BRAND_ID, null);
        var draft = BriefResolver.resolve(product(in, context), context, day);
        assertThat(draft.target()).isEqualTo("기존 제품 대상");
    }

	@Test
	void productAndSubjectKeepTheirDifferentWhitespaceRules() {
		var in = input(Genre.GOODS, null, null, null, null, topic());
		assertThat(in.productDraft(null, ctx.product(), ctx, java.time.LocalDate.of(2026, 10, 22)).tone()).isEqualTo("말투");
		assertThat(in.productTarget()).isEqualTo("대상");
		assertThat(in.subjectDraft(new AdContext(ctx.brand(), null, List.of(), List.of()), java.time.LocalDate.of(2026, 10, 22)).tone()).isEqualTo("  말투  ");
	}

	@Test
	void rememberedOptionsFillOnlyUnchosenOptions() {
		var picked = new Look("#123456", true, false, PhotoUse.AUTO, null, null, null);
		var remembered = new Look("#ffffff", false, true, PhotoUse.ALL, null, false, true);
		var style = input(null, null, null, null, picked, null).productDraft(remembered, ctx.product(), ctx, java.time.LocalDate.of(2026, 10, 22));
		assertThat(style.look().photoUse()).isEqualTo(PhotoUse.AUTO);
		assertThat(style.look().color()).isEqualTo("#123456");
		assertThat(style.look().showPrice()).isFalse();
		assertThat(style.look().cutout()).isTrue();
	}

	@Test
	void unavailableGenresKeepEachErrorMessage() {
		assertThatThrownBy(() -> product(input(Genre.MUSIC, null, null, null, null, null), ctx))
				.isInstanceOf(BadRequestException.class).hasMessage(Genre.MUSIC.label() + ": " + Genre.MUSIC.notReady());
		assertThatThrownBy(() -> input(Genre.MUSIC, null, null, null, null, topic())
				.subjectDraft(new AdContext(ctx.brand(), null, List.of(), List.of()), java.time.LocalDate.of(2026, 10, 22)))
				.isInstanceOf(BadRequestException.class).hasMessage("아직 지원하지 않는 장르입니다");
	}

	@ParameterizedTest
	@ValueSource(ints = {0, 2, 11})
	void productRejectsCountsOutsideTemplateRange(int count) {
		assertThatThrownBy(() -> product(input(Genre.GOODS, TemplateType.PRODUCT_INTRO, count, null, null, null), ctx))
				.isInstanceOf(BadRequestException.class).hasMessage(CardCount.forTemplate(TemplateType.PRODUCT_INTRO)
						.templateMessage(TemplateType.PRODUCT_INTRO));
	}

	@ParameterizedTest
	@ValueSource(ints = {3, 10})
	void productAcceptsTemplateRangeEnds(int count) {
		assertThat(product(input(Genre.GOODS, TemplateType.PRODUCT_INTRO, count, null, null, null), ctx).cardCount()).isEqualTo(CardCount.forProduct(TemplateType.PRODUCT_INTRO, count, 3, 0).value());
	}

	@Test
	void allPhotosExcludeLogoAndNeverOverrideExplicitCount() {
		var photos = new ArrayList<AdPhoto>();
		for (int i = 0; i < 8; i++) photos.add(new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID,
				AdPhoto.Kind.SCENE, "photo", "image/jpeg", "photo"));
		photos.add(new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, null, AdPhoto.Kind.LOGO, "logo", "image/png", "logo"));
		var context = new AdContext(ctx.brand(), ctx.product(), ctx.facts(), photos);
		var all = new Look(null, null, null, PhotoUse.ALL, null, null, null);
		assertThat(context.photoCount()).isEqualTo(8);
		assertThat(context.sceneCount()).isEqualTo(8);
		assertThat(product(input(Genre.GOODS, TemplateType.PRODUCT_INTRO, null, null, all, null), context).cardCount())
				.isEqualTo(CardCount.toFitPhotos(TemplateType.PRODUCT_INTRO, 6, 8).value());
		assertThat(product(input(Genre.GOODS, TemplateType.PRODUCT_INTRO, 4, null, all, null), context).cardCount()).isEqualTo(4);
	}

	@Test
	void topicUsesInfoInterestAndTopicMessageEvenWhenProductTemplateWasChosen() {
		var draft = input(null, TemplateType.FASHION_LOOK, null, "ignored", null, topic())
				.subjectDraft(new AdContext(ctx.brand(), null, List.of(), List.of()), java.time.LocalDate.of(2026, 10, 22));
		assertThat(draft.template()).isEqualTo(TemplateType.INFO);
		assertThat(draft.goal()).isEqualTo(Goal.INTEREST);
		assertThat(draft.keyFactId()).isEqualTo("topic_01");
		assertThat(draft.keyMessage()).isEqualTo("정리하는 법");
		assertThat(draft.notes()).containsExactly("추가 요청");
	}

	@Test
	void everyGroupedProductNeedsEvidenceAndChosenFactMustHaveEvidence() {
		var subject = group();
		var in = input(null, null, null, "p2_02", null, subject);
		assertThatThrownBy(() -> in.subjectDraft(groupContext(subject, List.of(fact("p1_01", "근거"))), java.time.LocalDate.of(2026, 10, 22)))
				.isInstanceOf(BadRequestException.class).hasMessage("두 번째 제품의 특징과 근거를 하나 이상 적어주세요");
		var context = groupContext(subject, List.of(fact("p1_01", "근거"), fact("p2_01", "근거"), fact("p2_02", null)));
		assertThatThrownBy(() -> in.subjectDraft(context, java.time.LocalDate.of(2026, 10, 22))).isInstanceOf(BadRequestException.class).hasMessage("강조할 특징의 근거를 적어주세요");
		var draft = input(null, null, null, null, null, subject).subjectDraft(context, java.time.LocalDate.of(2026, 10, 22));
		assertThat(draft.keyFactId()).isEqualTo("p1_01");
		assertThat(draft.goal()).isEqualTo(Goal.PURCHASE);
	}

	@Test
	void invalidSelectedFactKeepsProductAndSubjectMessages() {
		assertThatThrownBy(() -> product(input(Genre.GOODS, null, null, "missing", null, null), ctx))
				.hasMessage("강조할 장점을 다시 골라주세요");
		var subject = group();
		assertThatThrownBy(() -> input(null, null, null, "missing", null, subject)
				.subjectDraft(groupContext(subject, List.of(fact("p1_01", "근거"), fact("p2_01", "근거"))), java.time.LocalDate.of(2026, 10, 22)))
				.hasMessage("강조할 특징을 다시 골라주세요");
	}

	@Test
	void groupCountMustFitItsProducts() {
		var subject = group();
		assertThatThrownBy(() -> input(null, null, 3, null, null, subject)
				.subjectDraft(groupContext(subject, List.of(fact("p1_01", "근거"), fact("p2_01", "근거"))), java.time.LocalDate.of(2026, 10, 22)))
				.hasMessage("고른 제품과 구성을 소개하려면 4~10장이 필요해요");
	}

	@Test
	void choiceRequiresPhotosScenesAndSupportedGenre() {
		var choice = new CreativeChoice(CreativeChoice.VERSION, CreativeChoice.Direction.LIFESTYLE,
				Set.of(CreativeChoice.Preference.BIG_PHOTO), CreativeChoice.Layout.PHOTO_FIRST);
		var look = new Look(null, null, null, null, null, null, null, choice);
		assertThatThrownBy(() -> product(input(Genre.APP, null, null, null, look, null), ctx))
				.hasMessage("앱 광고는 예시 선택을 해제하고 기존 화면 캡처 구성을 사용해주세요");
		assertThatThrownBy(() -> product(input(Genre.GOODS, null, null, null, look, null), ctx))
				.hasMessage("고른 광고 예시를 만들려면 제품 사진을 올려주세요");
		var photo = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.PRODUCT,
				"photo", "image/jpeg", "photo");
		assertThatThrownBy(() -> product(input(Genre.GOODS, null, null, null, look, null),
				new AdContext(ctx.brand(), ctx.product(), ctx.facts(), List.of(photo))))
				.hasMessage("생활 장면형은 실제 사용 장면 사진을 올리고 사진 종류를 사용 장면으로 표시해주세요");
	}
}
