package app.briefly.ad.domain.brief;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.BriefDraft;
import app.briefly.ad.domain.look.CardStyle;
import app.briefly.ad.domain.look.Look;
import app.briefly.ad.domain.BriefField;
import app.briefly.ad.domain.BriefQuestion;
import app.briefly.ad.domain.Goal;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.support.Samples;

class BriefResolverTest {

	AdContext ctx = Samples.ctx();

    @Test
    void automaticStyleWaitsForGoalAndExplicitChoiceSurvives() {
        var b = BriefDraft.empty().toBuilder();
        b.brandId = Samples.BRAND_ID;
        b.productId = Samples.PRODUCT_ID;
        b.template = TemplateType.PRODUCT_INTRO;
        b.keyFactId = "fact_01";
        b.look = Look.NONE.withCardStyle(CardStyle.AUTO);
        var partial = BriefResolver.resolve(b.build(), ctx, java.time.LocalDate.of(2026, 10, 22));
        assertThat(partial.look().cardStyle()).isEqualTo(CardStyle.AUTO);
        var event = BriefResolver.resolve(BriefResolver.applyAnswers(partial, Map.of(BriefField.GOAL, "EVENT"), ctx), ctx, java.time.LocalDate.of(2026, 10, 22));
        assertThat(event.look().cardStyle()).isEqualTo(CardStyle.BOLD);
        b.goal = Goal.PURCHASE;
        b.notes.add("고급스럽게 만들어주세요");
        assertThat(BriefResolver.resolve(b.build(), ctx, java.time.LocalDate.of(2026, 10, 22)).look().cardStyle()).isEqualTo(CardStyle.PREMIUM);
        b.look = b.look.withCardStyle(CardStyle.CASUAL);
        assertThat(BriefResolver.resolve(b.build(), ctx, java.time.LocalDate.of(2026, 10, 22)).look().cardStyle()).isEqualTo(CardStyle.CASUAL);
    }


	@Test
	void photoOnlyCannotBeInferredAndManualAnswersRecheckPhotoCount() {
		var draft = BriefResolver.applyExtraction(BriefDraft.empty(),
				new BriefExtraction(null, TemplateType.PHOTO_ONLY, null, List.of()), ctx);
		assertThat(draft.template()).isNull();
		var manual = BriefResolver.applyAnswers(draft, Map.of(BriefField.TEMPLATE, "PHOTO_ONLY"), ctx);
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> BriefResolver.resolve(manual, ctx, java.time.LocalDate.of(2026, 10, 22)))
				.hasMessage("사진만 구성은 사진이 2장 이상 필요해요");
	}

	@Test
	void userChosenValuesAreNotMarkedAutoAndNeedNoQuestions() {
		var b = BriefDraft.empty().toBuilder();
		b.brandId = Samples.BRAND_ID;
		b.productId = Samples.PRODUCT_ID;
		b.goal = Goal.PURCHASE;
		b.template = TemplateType.PRODUCT_INTRO;
		b.keyFactId = "fact_01";
		b.keyMessage = "보온 12시간";
		var d = BriefResolver.resolve(b.build(), ctx, java.time.LocalDate.of(2026, 10, 22));
		assertThat(d.questions()).isEmpty();
		assertThat(d.isComplete()).isTrue();
		assertThat(d.autoFilled()).doesNotContain(BriefField.GOAL, BriefField.TEMPLATE, BriefField.KEY_MESSAGE);
	}

	@Test
	void emptyRequestAsksEverythingAtOnce() {
		var d = start(BriefExtraction.none());
		assertThat(fields(d)).containsExactly(BriefField.GOAL, BriefField.TEMPLATE, BriefField.KEY_MESSAGE);
		assertThat(d.isComplete()).isFalse();
		// 타깃·말투는 브랜드 기본값, (자동) 표시
		assertThat(d.target()).isEqualTo("20대 후반 직장인 여성");
		assertThat(d.autoFilled()).contains(BriefField.TARGET, BriefField.TONE);
	}

	@Test
	void inferredGoalIsStillConfirmedAndTemplatesAreRecommended() {
		var d = start(new BriefExtraction(Goal.PURCHASE, null, "fact_01", List.of()));
		assertThat(d.goal()).isEqualTo(Goal.PURCHASE);
		assertThat(d.autoFilled()).contains(BriefField.GOAL, BriefField.KEY_MESSAGE, BriefField.EVIDENCE);
		assertThat(fields(d)).containsExactly(BriefField.GOAL, BriefField.TEMPLATE);
		BriefQuestion goalQ = d.questions().getFirst();
		assertThat(goalQ.options()).filteredOn(BriefQuestion.Option::recommended)
				.extracting(BriefQuestion.Option::value).containsExactly("PURCHASE");
		BriefQuestion templateQ = d.questions().get(1);
		assertThat(templateQ.options()).hasSize(2);
		assertThat(templateQ.options().getFirst().value()).isEqualTo("MIXED");
		// 근거는 사실에서 자동으로 붙는다
		assertThat(d.evidence()).containsExactly("fact_01");
	}

	@Test
	void answersCompleteTheBrief() {
		var d = start(new BriefExtraction(Goal.PURCHASE, null, "fact_01", List.of("경쟁 제품 언급 금지")));
		d = BriefResolver.applyAnswers(d, Map.of(BriefField.GOAL, "PURCHASE", BriefField.TEMPLATE, "PRODUCT_INTRO"), ctx);
		d = BriefResolver.resolve(d, ctx, java.time.LocalDate.of(2026, 10, 22));
		assertThat(d.questions()).isEmpty();
		assertThat(d.isComplete()).isTrue();
		var brief = d.toBrief();
		assertThat(brief.template()).isEqualTo(TemplateType.PRODUCT_INTRO);
		assertThat(brief.keyMessage()).isEqualTo("보온 12시간");
		assertThat(brief.notes()).containsExactly("경쟁 제품 언급 금지");
		assertThat(d.autoFilled()).doesNotContain(BriefField.GOAL, BriefField.TEMPLATE);
	}

	@Test
	void factWithoutEvidenceBlocksUntilEvidenceIsGiven() {
		var d = start(BriefExtraction.none());
		d = BriefResolver.applyAnswers(d, Map.of(BriefField.GOAL, "PURCHASE", BriefField.TEMPLATE, "PRODUCT_INTRO",
				BriefField.KEY_MESSAGE, "fact_04"), ctx);
		d = BriefResolver.resolve(d, ctx, java.time.LocalDate.of(2026, 10, 22));
		assertThat(fields(d)).containsExactly(BriefField.EVIDENCE);
		assertThat(d.questions().getFirst().allowFreeText()).isTrue();
		// 글로 쓰지 않아도 흔한 근거를 버튼으로 고를 수 있다
		assertThat(d.questions().getFirst().options()).extracting(BriefQuestion.Option::value)
				.contains("제품·포장에 표시된 정보", "자체 시험·측정 결과");
		assertThat(d.isComplete()).isFalse();
		// 고른 근거로 진행 (서비스 계층이 사실 목록에 저장한 뒤 다시 resolve하는 것은 RequestToPreviewFlowTest)
	}

	@Test
	void aiPickedFactWithoutEvidenceIsSwappedForAProvenOne() {
		// AI가 근거 없는 장점(fact_04)을 골라도 근거 있는 장점으로 바꿔서 근거를 되묻지 않는다
		var d = start(new BriefExtraction(Goal.PURCHASE, TemplateType.PRODUCT_INTRO, "fact_04", List.of()));
		assertThat(d.keyFactId()).isNotEqualTo("fact_04");
		assertThat(ctx.fact(d.keyFactId()).orElseThrow().hasEvidence()).isTrue();
		assertThat(fields(d)).doesNotContain(BriefField.EVIDENCE);
		assertThat(d.autoFilled()).contains(BriefField.KEY_MESSAGE);
	}

	@Test
	void keyMessageQuestionRecommendsAFactWithEvidence() {
		var d = start(BriefExtraction.none());
		var keyQ = d.questions().stream().filter(q -> q.field() == BriefField.KEY_MESSAGE).findFirst().orElseThrow();
		assertThat(keyQ.options()).filteredOn(BriefQuestion.Option::recommended).singleElement()
				.satisfies(o -> assertThat(ctx.fact(o.value()).orElseThrow().hasEvidence()).isTrue());
	}

	@Test
	void appGenreCanPointToTheServiceItselfAsEvidence() {
		var b = BriefDraft.empty().toBuilder();
		b.brandId = Samples.BRAND_ID;
		b.productId = Samples.PRODUCT_ID;
		b.genre = app.briefly.ad.domain.Genre.APP;
		var d = BriefResolver.applyAnswers(b.build(), Map.of(BriefField.GOAL, "PURCHASE", BriefField.TEMPLATE, "APP_SHOWCASE",
				BriefField.KEY_MESSAGE, "fact_04"), ctx);
		d = BriefResolver.resolve(d, ctx, java.time.LocalDate.of(2026, 10, 22));
		assertThat(d.questions().getFirst().options()).extracting(BriefQuestion.Option::value)
				.first().isEqualTo("서비스에서 직접 확인할 수 있는 기능");
	}

	@Test
	void unknownFactCodeFromAiIsIgnored() {
		var d = start(new BriefExtraction(Goal.PURCHASE, null, "fact_99", List.of()));
		assertThat(d.keyFactId()).isNull();
		assertThat(fields(d)).contains(BriefField.KEY_MESSAGE);
	}

	private BriefDraft start(BriefExtraction ex) {
		var b = BriefDraft.empty().toBuilder();
		b.brandId = Samples.BRAND_ID;
		b.productId = Samples.PRODUCT_ID;
		return BriefResolver.resolve(BriefResolver.applyExtraction(b.build(), ex, ctx), ctx, java.time.LocalDate.of(2026, 10, 22));
	}

	private static List<BriefField> fields(BriefDraft d) {
		return d.questions().stream().map(BriefQuestion::field).toList();
	}
}
