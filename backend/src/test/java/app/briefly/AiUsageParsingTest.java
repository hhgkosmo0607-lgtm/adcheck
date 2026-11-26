package app.briefly;

import static org.assertj.core.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.ad.adapter.out.ai.BriefNormalizer;
import app.briefly.ad.adapter.out.ai.PromptAssembler;
import app.briefly.catalog.adapter.out.ai.FactPrompts;
import app.briefly.catalog.adapter.out.ai.FactSuggester;
import app.briefly.catalog.application.port.FactSuggesterAi;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.ai.Stage;
import app.briefly.support.Samples;
import app.briefly.support.ScriptedLlmClient;

/** 답 JSON을 못 읽어도 청구된 호출은 잃지 않는다. */
class AiUsageParsingTest {
	final JsonMapper mapper = JsonMapper.builder().build();

	@Test void briefInvalidJsonRetainsUsage() {
		var llm = new ScriptedLlmClient().on(Stage.BRIEF, "잘못된 JSON");
		var reply = new BriefNormalizer(llm, new PromptAssembler(), mapper).extract("광고", Samples.ctx());
		assertThat(reply.succeeded()).isFalse();
		assertThat(reply.usages()).hasSize(1);
		assertThat(reply.usages().getFirst().stage()).isEqualTo(Stage.BRIEF);
	}

	@Test void factsInvalidJsonRetainsUsage() {
		var llm = new ScriptedLlmClient().on(Stage.FACTS, "잘못된 JSON");
		assertThatThrownBy(() -> new FactSuggester(llm, new FactPrompts(), mapper).suggest(Samples.ctx(), "페이지", List.of()))
			.isInstanceOf(FactSuggesterAi.Failed.class)
			.satisfies(e -> assertThat(((FactSuggesterAi.Failed)e).usages()).hasSize(1));
	}

	@Test void oldContentJsonHasNoReasoningField() {
		var old = mapper.readValue("{\"stage\":\"COPY\",\"model\":\"old\",\"promptTokens\":1,\"completionTokens\":2,\"costUsd\":0,\"durationMs\":3}", LlmUsage.class);
		assertThat(old.reasoningTokens()).isZero();
		assertThat(old.completionTokens()).isEqualTo(2);
	}
}
