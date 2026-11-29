package app.adcheck.ad.adapter.out.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.support.Samples;
import app.adcheck.support.ScriptedLlmClient;

/** 카드 디자인 요청: 카드별 문장·사진·채울 자리를 넘기고, 답을 읽어 디자인으로. 고치기는 걸린 카드만 바꿔 합친다. */
class CardDesignerTest {

	final JsonMapper mapper = JsonMapper.builder().build();

	RenderInput input() {
		var photo = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
		return new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(1, photo, 3, photo), null);
	}

	@Test
	void sendsCardsWithTextsPhotosAndFillsAndReadsTheDesign() {
		var llm = new ScriptedLlmClient().on(Stage.DESIGN, """
				{"concept":"따뜻한 에디토리얼","css":"h1{font-size:96px}",
				 "cards":[{"index":1,"html":"<h1 data-slot=\\"title\\"></h1>"},{"index":2,"html":"<p data-slot=\\"body\\"></p>"}]}""");
		List<LlmUsage> usages = new ArrayList<>();
		CardDesign d = new CardDesigner(llm, new PromptAssembler(), mapper)
				.design(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), input(), usages);

		assertThat(d.concept()).isEqualTo("따뜻한 에디토리얼");
		assertThat(d.cards()).extracting(CardDesign.Card::index).containsExactly(1, 2);
		assertThat(usages).hasSize(1);
		var call = llm.calls.getFirst();
		assertThat(call.images()).hasSize(2);
		assertThat(call.user()).contains("1. COVER", "칸 title: \"아침 커피, 퇴근길에도 따뜻하게\"", "첨부 1번째 사진",
				"2. PROBLEM", "사진: 없음", "8. CTA", "product(\"온기로 데일리 텀블러 480ml\")", "price(\"29,000원\")");
	}

	@Test
	void unreadableAnswerMeansNoDesign() {
		var llm = new ScriptedLlmClient().on(Stage.DESIGN, "{}");
		assertThat(new CardDesigner(llm, new PromptAssembler(), mapper)
				.design(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), input(), new ArrayList<>())).isNull();
	}

	@Test
	void failedCallIsStillRecordedWithTheBilledCost() {
		LlmClient refusing = call -> {
			throw new LlmException(LlmException.Kind.REFUSED, "거절", new BigDecimal("0.0123"));
		};
		List<LlmUsage> usages = new ArrayList<>();
		var prev = new CardDesign("처음", "h1{}", List.of(new CardDesign.Card(1, "<h1>one</h1>")));
		CardDesign d = new CardDesigner(refusing, new PromptAssembler(), mapper).fix(Samples.brief(TemplateType.PRODUCT_INTRO),
				Samples.ctx(), input(), prev, Map.of(1, List.of("'title' 칸이 없습니다")), usages);

		assertThat(d).isNull();
		assertThat(usages).singleElement().satisfies(u -> {
			assertThat(u.stage()).isEqualTo(Stage.DESIGN);
			assertThat(u.model()).isEqualTo(LlmException.FAILED_MODEL);
			assertThat(u.promptTokens()).isZero();
			assertThat(u.completionTokens()).isZero();
			assertThat(u.costUsd()).isEqualByComparingTo("0.0123");
			assertThat(u.provider()).isNull();
		});
	}

	@Test
	void failedCallWithoutChargeIsRecordedWithoutCost() {
		LlmClient down = call -> {
			throw new LlmException(LlmException.Kind.UNAVAILABLE, "연결 안 됨");
		};
		List<LlmUsage> usages = new ArrayList<>();
		assertThat(new CardDesigner(down, new PromptAssembler(), mapper)
				.design(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), input(), usages)).isNull();
		assertThat(usages).singleElement().satisfies(u -> {
			assertThat(u.promptTokens()).isZero();
			assertThat(u.costUsd()).isNull();
		});
	}

	@Test
	void failedFirstAttemptBeforeTheFallbackAnswerIsRecordedToo() {
		LlmClient fallback = call -> new app.adcheck.platform.ai.LlmResult("답이 JSON이 아님",
				new LlmUsage(call.stage(), "backup", 10, 5, new BigDecimal("0.001"), 7),
				List.of(new LlmUsage(call.stage(), "failed:first", 0, 0, new BigDecimal("0.02"), 3)));
		List<LlmUsage> usages = new ArrayList<>();
		assertThat(new CardDesigner(fallback, new PromptAssembler(), mapper)
				.design(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), input(), usages)).isNull();
		assertThat(usages).extracting(LlmUsage::model).containsExactly("failed:first", "backup");
	}

	@Test
	void unparseableAnswerIsRecordedOnce() {
		var llm = new ScriptedLlmClient().on(Stage.DESIGN, "답이 JSON이 아님");
		List<LlmUsage> usages = new ArrayList<>();
		assertThat(new CardDesigner(llm, new PromptAssembler(), mapper)
				.design(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), input(), usages)).isNull();
		assertThat(usages).singleElement().extracting(LlmUsage::model).isEqualTo("test/scripted");
	}

	@Test
	void fixReplacesOnlyTheFlaggedCardsAndSendsTheProblems() {
		var llm = new ScriptedLlmClient().on(Stage.DESIGN, """
				{"cards":[{"index":2,"html":"<p data-slot=\\"body\\" class=\\"fixed\\"></p>"}]}""");
		var prev = new CardDesign("처음", "h1{}", List.of(new CardDesign.Card(1, "<h1>one</h1>"), new CardDesign.Card(2, "<p>two</p>")));
		CardDesign d = new CardDesigner(llm, new PromptAssembler(), mapper).fix(Samples.brief(TemplateType.PRODUCT_INTRO),
				Samples.ctx(), input(), prev, Map.of(2, List.of("'title' 칸이 없습니다")), new ArrayList<>());

		assertThat(d.card(1).orElseThrow().html()).isEqualTo("<h1>one</h1>");
		assertThat(d.card(2).orElseThrow().html()).contains("fixed");
		assertThat(d.css()).isEqualTo("h1{}");
		assertThat(llm.calls.getFirst().user()).contains("## 고칠 점", "2번 카드: 'title' 칸이 없습니다", "## 이전 디자인");
	}

	@Test
	void optionsAreToldToTheDesigner() {
		var llm = new ScriptedLlmClient().on(Stage.DESIGN, "{}");
		var photo = new RenderInput.Image(Samples.photo(new Color(0xD9C6B0), new Color(0x8A6E55)), "image/jpeg");
		var in = new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(1, photo, 3, photo), null, 0L,
				false, new RenderInput.Options(RenderInput.TextLayout.SEPARATE, false, java.util.Set.of(3)));
		new CardDesigner(llm, new PromptAssembler(), mapper).design(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), in,
				new ArrayList<>());
		assertThat(llm.calls.getFirst().user()).contains("사용자가 고른 광고 옵션", "사진과 글 따로", "가격: 넣지 않는다",
				"누끼 사진 카드: 3번", "사진: 누끼(배경을 지운 투명 PNG 제품 사진)").doesNotContain("price(\"29,000원\")");
	}
}
