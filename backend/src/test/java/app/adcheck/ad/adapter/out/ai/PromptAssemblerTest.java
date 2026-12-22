package app.adcheck.ad.adapter.out.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.platform.ai.LlmImage;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.support.Samples;

/** 나누기 전 저장한 호출 전체를 비교한다. 기준 파일은 테스트 중 만들거나 고치지 않는다. */
class PromptAssemblerTest {
	@org.junit.jupiter.api.Test
	void chosenDirectionReachesPlanningCopyRewriteAndDesign() {
		var old = Samples.brief(TemplateType.PRODUCT_INTRO);
		var choice = new app.adcheck.ad.domain.look.CreativeChoice("choice-v1",
				app.adcheck.ad.domain.look.CreativeChoice.Direction.FEATURE,
				java.util.Set.of(app.adcheck.ad.domain.look.CreativeChoice.Preference.SHORT_COPY),
				app.adcheck.ad.domain.look.CreativeChoice.Layout.COPY_FIRST);
		var brief = Samples.createBrief(old.brandId(), old.productId(), old.goal(), old.template(), old.keyMessage(), old.keyFactId(),
				old.evidence(), old.target(), old.tone(), old.notes(), new Look(null, null, null, null, null, null, null, choice), old.genre(), old.cardCount());
		var p = new PromptAssembler();
		var mapper = JsonMapper.builder().build();
		for (var call : List.of(p.plan(brief, Samples.ctx()), p.copy(brief, Samples.ctx(), "{}", null),
				p.rewrite(brief, Samples.ctx(), "{}", 1, "COVER", "짧게", null),
				p.fix(brief, Samples.ctx(), "{}", List.of("짧게"), List.of()),
				p.design(brief, Samples.ctx(), "카드", null, null, List.of())))
			assertThat(mapper.writeValueAsString(call)).contains("선택한 광고 방향", "제품 특징 중심", "조건을 생략하지 않는다");
	}


	@org.junit.jupiter.api.Test
	void chosenMoodReachesDesignAsHintButAutoDoesNot() {
		var old = Samples.brief(TemplateType.PRODUCT_INTRO);
		java.util.function.Function<app.adcheck.ad.domain.look.CardStyle, String> design = style -> new PromptAssembler().design(
				Samples.createBrief(old.brandId(), old.productId(), old.goal(), old.template(), old.keyMessage(), old.keyFactId(),
						old.evidence(), old.target(), old.tone(), old.notes(),
						new Look(null, null, null, null, null, null, null, null, null, style), old.genre(), old.cardCount()),
				Samples.ctx(), "카드", null, null, List.of()).user();
		assertThat(design.apply(app.adcheck.ad.domain.look.CardStyle.PREMIUM))
				.contains("카드 분위기", "분위기: 고급", "\"Noto Serif KR\"", "차분한 회색·베이지", "얇은 선");
		assertThat(design.apply(app.adcheck.ad.domain.look.CardStyle.AUTO)).doesNotContain("카드 분위기");
		assertThat(design.apply(null)).doesNotContain("카드 분위기");
	}

    @org.junit.jupiter.api.Test
    void mixedMaterialInstructionsReachEveryWritingAndReviewStageInBothVersions() {
        var old = Samples.brief(TemplateType.MIXED);
        var review = new app.adcheck.ad.domain.look.CreativeEvidence.Review(Samples.PRODUCT_ID, "등록한 후기 원문", "https://example.com/review", true);
        var look = new Look(null, null, null, null, null, null, null, null, new app.adcheck.ad.domain.look.AdExtras(review, null));
        var brief = Samples.createBrief(old.brandId(), old.productId(), old.goal(), old.template(), old.keyMessage(), old.keyFactId(), old.evidence(), null, null, List.of(), look, old.genre(), 4);
        for (var version : List.of("v1", "v2")) {
            var p = new PromptAssembler(version);
            for (var call : List.of(p.plan(brief, Samples.ctx()), p.copy(brief, Samples.ctx(), "{}", null),
                    p.rewrite(brief, Samples.ctx(), "{}", 3, "QUOTE", "다시", null),
                    p.fix(brief, Samples.ctx(), "{}", List.of("고침"), List.of()), p.review(brief, Samples.ctx(), "{}")))
                assertThat(call.user()).contains("혼합형", "등록한 후기 원문", "https://example.com/review", "120자");
        }
    }

    @org.junit.jupiter.api.Test
    void legacyLayoutNotesNeverReachAiButUserNotesRemain() {
        var notes = List.of("밝은 분위기", "생활 장면 사진을 광고에 사용해요",
                "빠지는 카드: 후기 자료가 없어요", "두 번째 요청\n  빠지는 카드: 생활 장면 사진이 없어요");
        assertThat(AdContextText.userNotes(notes)).containsExactly("밝은 분위기", "두 번째 요청");
        for (var template : List.of(TemplateType.MIXED, TemplateType.PHOTO_ONLY)) {
            var old = Samples.brief(template);
            var brief = Samples.createBrief(old.brandId(), old.productId(), old.goal(), template, old.keyMessage(), old.keyFactId(),
                    old.evidence(), old.target(), old.tone(), notes, old.look(), old.genre(), old.cardCount());
            for (var version : List.of("v1", "v2")) {
                var p = new PromptAssembler(version);
                assertThat(p.copy(brief, Samples.ctx(), "{}", null).user()).contains("밝은 분위기", "두 번째 요청")
                        .doesNotContain("생활 장면 사진을 광고에 사용해요", "빠지는 카드:");
                assertThat(p.plan(brief, Samples.ctx()).user()).contains("밝은 분위기")
                        .doesNotContain("생활 장면 사진을 광고에 사용해요", "빠지는 카드:");
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "새 대상"})
    void requestTargetOverridesStoredProductAndBrandAcrossWritingStages(String target) {
        var day = java.time.LocalDate.of(2026, 10, 23);
        var ctx = Samples.ctx().withProductTarget("예전 제품 대상");
        var assembly = new app.adcheck.ad.domain.brief.BriefAssembly(Samples.PRODUCT_ID, "", Goal.PURCHASE,
                TemplateType.PRODUCT_INTRO, "fact_01", target, null, Look.NONE, Genre.GOODS, 5, Samples.BRAND_ID, null);
        var draft = assembly.productDraft(null, ctx.product(), ctx, day);
        var resolved = app.adcheck.ad.domain.brief.BriefResolver.resolve(draft, ctx, day);
        var mapper = JsonMapper.builder().build();
        var brief = mapper.readValue(mapper.writeValueAsString(resolved), app.adcheck.ad.domain.BriefDraft.class).toBrief();
        String expected = target.isBlank() ? "특정 대상 없음 — 이 제품을 살 만한 누구나" : target;
        assertThat(brief.target()).isEqualTo(expected);
        assertThat(assembly.productTarget()).isEqualTo(target.isBlank() ? null : target);
        for (var version : List.of("v1", "v2")) {
            var p = new PromptAssembler(version);
            for (var call : List.of(p.plan(brief, ctx), p.copy(brief, ctx, "{}", null),
                    p.rewrite(brief, ctx, "{}", 1, "COVER", "짧게", null))) {
                assertThat(call.user()).contains("타깃: " + expected).doesNotContain("예전 제품 대상", ctx.brand().target());
            }
            var photoBrief = Samples.createBrief(brief.brandId(), brief.productId(), brief.goal(), TemplateType.PHOTO_ONLY,
                    brief.keyMessage(), brief.keyFactId(), brief.evidence(), brief.target(), brief.tone(), brief.notes());
            assertThat(p.copy(photoBrief, ctx, "{}", null).user()).contains(expected).doesNotContain("예전 제품 대상");
        }
    }

	@ParameterizedTest
	@ValueSource(strings = {"single", "products", "topic", "beauty"})
	void matchesOriginalCalls(String scenario) throws Exception {
		var mapper = JsonMapper.builder().build();
		try (var in = getClass().getResourceAsStream("/prompts-golden/" + scenario + ".json")) {
			assertThat(in).as("나누기 전 기준 파일: %s", scenario).isNotNull();
			String expected = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			// 모든 필드와 이미지 바이트를 비교한다. 문자열의 공백·줄바꿈도 그대로 검사한다.
			assertThat(mapper.readTree(mapper.writeValueAsString(calls(scenario)))).isEqualTo(mapper.readTree(expected));
		}
	}

	static Map<String, Object> calls(String scenario) {
		AdContext ctx = Samples.ctx();
		Brief brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		if (scenario.equals("products") || scenario.equals("topic")) {
			var second = new AdProduct(UUID.fromString("00000000-0000-0000-0000-00000000c002"), Samples.BRAND_ID,
					"온기로 머그 300ml", " ", null, "집에서 커피를 마시는 사람");
			var subject = new AdSubject(scenario.equals("topic") ? AdSubject.Mode.TOPIC : AdSubject.Mode.PRODUCTS,
					"커피를 따뜻하게 마시는 법", "뚜껑과 예열을 설명한다.\n관련 제품도 소개한다.",
					List.of(Samples.PRODUCT_ID, second.id()), List.of());
			ctx = new AdContext(Samples.brand(), Samples.product(), List.of(
					new AdFact(Samples.PRODUCT_ID, "p1_fact_01", "보온 12시간", "자체 시험"),
					new AdFact(second.id(), "p2_fact_01", "손잡이가 넓음", null)), List.of(),
					List.of(Samples.product(), second));
			brief = Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.INFO,
					"따뜻한 커피", "p1_fact_01", List.of("p1_fact_01"), "커피를 좋아하는 사람", "차분함",
					List.of("제품 특징을 섞지 않기", "자료 참고"), new Look("#123456", false, true), Genre.GOODS, 7, subject);
		} else if (scenario.equals("beauty")) {
			// 브랜드 분류가 일반이어도 화장품 장르를 검수에 반영한다. 브랜드 기본값이 없는 경우도 고정한다.
			var brand = new AdBrand(Samples.BRAND_ID, "맑음", null, null, AdBrand.Category.GENERAL, List.of(), null);
			var product = new AdProduct(Samples.PRODUCT_ID, Samples.BRAND_ID, "맑음 크림 50ml", null, null);
			ctx = new AdContext(brand, product, List.of(), List.of());
			brief = Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.PRODUCT_INTRO,
					"촉촉한 사용감", null, List.of(), " ", "", List.of(), Look.NONE, Genre.BEAUTY, 5);
		}
		var assembler = new PromptAssembler("v1");
		var calls = new LinkedHashMap<String, Object>();
		String plan = "{\"cards\":[{\"index\":1,\"role\":\"COVER\"}]}";
		String copy = "{\"cards\":[{\"index\":1,\"slots\":[{\"name\":\"title\",\"text\":\"따뜻한 하루\"}]}]}";
		var feedback = List.of("근거 있는 표현만 쓰기", "끝맺음 반복 피하기");
		calls.put("brief", assembler.brief("따뜻한 하루를 소개해주세요.\n제품 정보 참고", ctx));
		calls.put("plan", assembler.plan(brief, ctx));
		calls.put("copy-null", assembler.copy(brief, ctx, plan, null));
		calls.put("copy-empty", assembler.copy(brief, ctx, plan, List.of()));
		calls.put("copy-feedback", assembler.copy(brief, ctx, plan, feedback));
		calls.put("rewrite", assembler.rewrite(brief, ctx, copy, 1, "COVER", "  짧고 담백하게  ", feedback));
		calls.put("rewrite-null", assembler.rewrite(brief, ctx, copy, 2, "BENEFIT", null, null));
		calls.put("rewrite-blank", assembler.rewrite(brief, ctx, copy, 2, "BENEFIT", " \n", List.of()));
		var lines = List.of("1번 title 최대 20자: 따뜻함을 오래 간직하는 하루 (글자 수 초과)", "2번 body: 근거 없는 표현");
		calls.put("fix", assembler.fix(brief, ctx, copy, lines, feedback));
		calls.put("fix-empty", assembler.fix(brief, ctx, copy, lines, List.of()));
		calls.put("shorten", assembler.shorten(lines));
		calls.put("review", assembler.review(brief, ctx, copy));
		calls.put("design", assembler.design(brief, ctx, "1. COVER\n사진: 첨부 1", null, null,
				List.of(new LlmImage(new byte[] {1, 2, 3}, "image/png"), new LlmImage(new byte[] {4, 5}, "image/jpeg"))));
		calls.put("design-feedback", assembler.design(brief, ctx, "1. COVER", "{\"css\":\"h1 {}\"}", feedback, List.of()));
		calls.put("design-empty", assembler.design(brief, ctx, "1. COVER", null, List.of(), null));
		calls.put("photoSystem", assembler.photoSystem());
		calls.put("templateSpec", PromptAssembler.templateSpec(brief.template(), brief.specs()));
		return calls;
	}
	@ParameterizedTest
	@ValueSource(strings = {"REVIEW", "OFFER"})
	void evidenceReachesWritingReviewAndRepair(String direction) {
		var day = java.time.LocalDate.of(2026, 10, 19);
		var evidence = direction.equals("REVIEW")
				? new app.adcheck.ad.domain.look.CreativeEvidence(null, new app.adcheck.ad.domain.look.CreativeEvidence.Review(Samples.PRODUCT_ID, "손잡이가 편했어요", "https://example.com/review", true), null)
				: new app.adcheck.ad.domain.look.CreativeEvidence(null, null, new app.adcheck.ad.domain.look.CreativeEvidence.Offer(Samples.PRODUCT_ID, 30000L, 20000L, day, day.plusDays(1), "회원 한정", "https://example.com/event", "https://example.com/buy", true));
		var choice = new app.adcheck.ad.domain.look.CreativeChoice("choice-v1", app.adcheck.ad.domain.look.CreativeChoice.Direction.valueOf(direction), java.util.Set.of(app.adcheck.ad.domain.look.CreativeChoice.Preference.FLOW), app.adcheck.ad.domain.look.CreativeChoice.Layout.COPY_FIRST, evidence);
		var old = Samples.brief(TemplateType.PRODUCT_INTRO);
		var brief = Samples.createBrief(old.brandId(), old.productId(), old.goal(), old.template(), old.keyMessage(), old.keyFactId(), old.evidence(), old.target(), old.tone(), old.notes(), new Look(null,null,null,null,null,null,null,choice), old.genre(), old.cardCount());
		var ctx = app.adcheck.ad.domain.context.CreativeMaterials.apply(Samples.ctx(), choice, null, day);
		var p = new PromptAssembler(); var mapper = JsonMapper.builder().build();
		for (var call : List.of(p.plan(brief, ctx), p.copy(brief, ctx, "{}", null), p.rewrite(brief, ctx, "{}", 2, "BENEFIT", "", null), p.fix(brief, ctx, "{}", List.of("조건 유지"), List.of()), p.review(brief, ctx, "{}"))) {
			String json = mapper.writeValueAsString(call);
			assertThat(json).contains("creative_" + direction.toLowerCase(), "외부 검증 안 함");
			for (var required : app.adcheck.ad.domain.context.CreativeMaterials.requiredCaption(choice)) assertThat(json).contains(required);
		}
		var restored = mapper.readValue(mapper.writeValueAsString(brief), Brief.class);
		assertThat(restored.look().creativeChoice()).isEqualTo(choice);
	}


	@ParameterizedTest
	@ValueSource(strings = {"v1", "v2"})
	void foodGuideReachesPlanningWritingAndReview(String version) {
		var brief = Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.MIXED,
				"구수한 맛", "fact_01", List.of("fact_01"), "직장인", "", List.of(), Look.NONE, Genre.FOOD, 5);
		var p = new PromptAssembler(version);
		for (var call : List.of(p.plan(brief, Samples.ctx()), p.copy(brief, Samples.ctx(), "{}", null)))
			assertThat(call.user()).contains("일반 식품 광고의 원칙", "영양성분", "다이어트 효과");
		assertThat(p.review(brief, Samples.ctx(), "{}").user()).contains("## 품목 분류\n식품", "일반 식품 추가 기준");
	}
}
