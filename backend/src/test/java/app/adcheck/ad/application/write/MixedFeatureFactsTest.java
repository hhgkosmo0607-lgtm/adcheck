package app.adcheck.ad.application.write;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.ad.adapter.out.ai.PromptCopyAi;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.MixedLayout;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.MixedFlow;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.Samples;
import app.adcheck.support.ScriptedLlmClient;

/** 혼합형 특징 카드: 코드가 카드마다 다른 사실을 정해 주고, AI가 핵심 사실을 덧붙이거나 겹쳐 써도 광고를 완성한다. */
class MixedFeatureFactsTest {

	JsonMapper mapper = JsonMapper.builder().build();
	// 표지 → 특징 3장(2·3·4번) → 구매 안내
	Brief brief = Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.MIXED, "보온 12시간", "fact_01",
			List.of("fact_01"), null, null, List.of(), Look.NONE, Genre.GOODS, null, null,
			MixedLayout.resolve(List.of("fact_01", "fact_02", "fact_03"), false, ProductSpecs.NONE, null));

	/** 특징 카드 body·title에 붙일 사실 번호를 카드마다 정한 문안 */
	String copy(List<List<String>> bodies, List<List<String>> titles) {
		var texts = List.of("오래 따뜻한 텀블러", "아침 커피가 오후까지", "가방이 가벼워져요", "씻기도 간편해요", "오늘부터 따뜻하게");
		var bodyTexts = List.of("", "자체 시험에서 12시간 뒤에도 따뜻했어요", "280g이라 들고 다니기 편해요", "식기세척기에 넣어도 괜찮아요", "");
		var cards = new ArrayList<Map<String, Object>>();
		var roles = List.of("COVER", "BENEFIT", "BENEFIT", "BENEFIT", "CTA");
		for (int i = 0; i < 5; i++) {
			var slots = new ArrayList<Map<String, Object>>();
			int f = i - 1;
			slots.add(Map.of("name", "title", "text", texts.get(i), "factIds", f >= 0 && f < 3 ? titles.get(f) : List.of(), "generalKnowledge", false));
			if (i == 0) slots.add(Map.of("name", "subtitle", "text", "하루 종일 함께", "factIds", List.of("fact_01"), "generalKnowledge", false));
			else if (i == 4) slots.add(Map.of("name", "body", "text", "프로필 링크에서 확인해요", "factIds", List.of(), "generalKnowledge", false));
			else slots.add(Map.of("name", "body", "text", bodyTexts.get(i), "factIds", bodies.get(f), "generalKnowledge", false));
			cards.add(Map.of("index", i + 1, "role", roles.get(i), "slots", slots));
		}
		return mapper.writeValueAsString(Map.of("cards", cards, "caption", "하루 종일 따뜻한 텀블러예요", "hashtags", List.of("#텀블러")));
	}

	CopyEngine engine(ScriptedLlmClient llm) {
		return new CopyEngine(new PromptCopyAi(llm, new PromptAssembler(), mapper), 2);
	}

	@Test
	void promptMarksAssignedFactOnEachFeatureCard() {
		assertThat(brief.specs()).extracting(s -> s.role())
				.containsExactly(CardRole.COVER, CardRole.BENEFIT, CardRole.BENEFIT, CardRole.BENEFIT, CardRole.CTA);
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}")
				.on(Stage.COPY, copy(List.of(List.of("fact_01"), List.of("fact_02"), List.of("fact_03")), List.of(List.of(), List.of(), List.of())))
				.on(Stage.REVIEW, "{\"issues\":[]}");
		engine(llm).run(brief, Samples.ctx(), stage -> {});
		var prompt = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).findFirst().orElseThrow().user();
		assertThat(prompt).contains("2. BENEFIT", "[이 카드는 fact_01만: factIds=[fact_01]]",
				"[이 카드는 fact_02만: factIds=[fact_02]]", "[이 카드는 fact_03만: factIds=[fact_03]]");
	}

	/** 실제 실패와 같은 모양: AI가 핵심 사실(fact_01)을 모든 특징 카드 제목·본문에 덧붙였다 */
	@Test
	void keyFactAddedToEveryFeatureCardIsNarrowedWithoutRetry() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}")
				.on(Stage.COPY, copy(List.of(List.of("fact_01"), List.of("fact_01", "fact_02"), List.of("fact_03", "fact_01")),
						List.of(List.of("fact_01"), List.of("fact_01"), List.of("fact_01"))))
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(brief, Samples.ctx(), stage -> {});
		var cards = result.copy().cards();
		assertThat(cards.get(1).slot("body").factIds()).containsExactly("fact_01");
		assertThat(cards.get(2).slot("body").factIds()).containsExactly("fact_02");
		assertThat(cards.get(2).slot("title").factIds()).isEmpty();
		assertThat(cards.get(3).slot("body").factIds()).containsExactly("fact_03");
		assertThat(llm.count(Stage.COPY)).isEqualTo(1);
		assertThat(result.copyAttempts()).isEqualTo(1);
	}

	/** 4번 카드가 핵심 사실을 다시 썼다: 그 칸만 정해 준 사실로 고치게 하고 완성한다 */
	@Test
	void repeatedFactIsRepairedWithAssignedFact() {
		var fixed = "{\"items\":[{\"card\":4,\"slot\":\"body\",\"text\":\"식기세척기에 넣어도 괜찮아요\",\"factIds\":[\"fact_03\"]}]}";
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}")
				.on(Stage.COPY, copy(List.of(List.of("fact_01"), List.of("fact_02"), List.of("fact_01")), List.of(List.of(), List.of(), List.of())), fixed)
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(brief, Samples.ctx(), stage -> {});
		assertThat(result.copy().cards().get(3).slot("body").factIds()).containsExactly("fact_03");
		var fixPrompt = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList().get(1).user();
		assertThat(fixPrompt).contains("card 4 / slot body", "fact_03 사실 하나만");
		assertThat(llm.count(Stage.COPY)).isEqualTo(2);
	}

	/** AI가 끝까지 정해 준 사실을 쓰지 않으면 그 특징 카드를 빼고 장수를 줄여 완성한다 (다른 사실로 바꿔 달지 않는다) */
	@Test
	void stillWrongFactDropsThatFeatureCard() {
		var wrong = copy(List.of(List.of("fact_01"), List.of("fact_02"), List.of("fact_02")), List.of(List.of(), List.of(), List.of()));
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, wrong).on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(brief, Samples.ctx(), stage -> {});
		assertThat(result.copy().cards()).extracting(c -> c.role())
				.containsExactly(CardRole.COVER, CardRole.BENEFIT, CardRole.BENEFIT, CardRole.CTA);
		assertThat(result.copy().cards()).extracting(c -> c.index()).containsExactly(1, 2, 3, 4);
		assertThat(result.notices()).singleElement().satisfies(n -> {
			assertThat(n.kind()).isEqualTo(CopyNotice.Kind.DROPPED);
			assertThat(n.message()).contains("식기세척기 사용 가능");
		});
		// 저장된 문안에 맞춘 브리프로 고치기·검사를 해도 카드 수가 맞는다
		var fitted = brief.fitTo(result.copy());
		assertThat(fitted.specs()).hasSize(4);
		assertThat(new MixedFlow(fitted).featureFacts()).containsExactly(Map.entry(2, "fact_01"), Map.entry(3, "fact_02"));
		assertThat(CopyValidator.validate(result.copy(), fitted, Samples.ctx())).isEmpty();
		// 다시 쓸 때 문제 칸과 정해 둔 사실을 알려 준다
		var rewrite = llm.calls.stream().filter(c -> c.stage() == Stage.COPY && c.user().contains("[이 카드는 fact_03만")).toList();
		assertThat(rewrite).hasSizeGreaterThan(1);
	}

	/** 핵심 사실 카드는 빼지 않는다: 정해 둔 사실 문장으로 바꿔 완성한다 */
	@Test
	void keyFactCardIsRewrittenFromFactInsteadOfDropped() {
		var wrong = copy(List.of(List.of("fact_02"), List.of("fact_02"), List.of("fact_03")), List.of(List.of(), List.of(), List.of()));
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, wrong).on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(brief, Samples.ctx(), stage -> {});
		assertThat(result.copy().cards()).hasSize(5);
		var body = result.copy().cards().get(1).slot("body");
		assertThat(body.factIds()).containsExactly("fact_01");
		assertThat(body.text()).isEqualTo("보온 12시간");
		assertThat(CopyValidator.validate(result.copy(), brief, Samples.ctx())).isEmpty();
	}
}
