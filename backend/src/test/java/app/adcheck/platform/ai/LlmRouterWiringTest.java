package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

import app.adcheck.platform.config.AnthropicProperties;
import app.adcheck.platform.config.GpuProperties;
import app.adcheck.platform.config.LlmRoutingProperties;
import app.adcheck.platform.config.OpenAiProperties;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.IntegrationTest;

/**
 * LLM_PROVIDER=routed로 서버를 띄우면 단계별 경로가 LlmClient가 되고, 설정(환경 변수 이름)이 제대로 묶이는지.
 * 키는 모두 비워 두므로 어떤 제공자도 부르지 않는다.
 */
@IntegrationTest
@TestPropertySource(properties = { "adcheck.llm.provider=routed", "adcheck.llm.route.copy=anthropic:claude-sonnet-5-5",
		"adcheck.llm.budget.anthropic=200", "adcheck.llm.prices=gpt-test=2/8", "adcheck.anthropic.effort.plan=high",
		// .env.example을 그대로 복사하면 이름만 있고 값이 빈 줄이 된다: 그때도 기본값으로 뜬다
		"adcheck.anthropic.model=", "adcheck.openai.base-url=", "adcheck.gpu.images=", "adcheck.gpu.json-mode=" })
class LlmRouterWiringTest {
	@Autowired ApplicationContext context;
	@Autowired LlmClient llm;
	@Autowired LlmRoutingProperties routing;
	@Autowired AnthropicProperties anthropic;
	@Autowired OpenAiProperties openAi;
	@Autowired GpuProperties gpu;

	@Test
	void routedModeUsesTheRouterAndFailsClearlyWithoutAnyKey() {
		assertThat(llm).isInstanceOf(LlmRouter.class);
		assertThat(context.getBean(ChatLlmClient.class)).isNotNull();
		assertThat(((LlmRouter) llm).configured()).isFalse();
		assertThatThrownBy(() -> llm.complete(LlmCall.json(Stage.COPY, "지시문", "내용"))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).kind()).isEqualTo(LlmException.Kind.AUTH));
	}

	@Test
	void settingsBindWithTheirDefaults() {
		assertThat(routing.routeFor("COPY")).isEqualTo("anthropic:claude-sonnet-5-5");
		assertThat(routing.routeFor("PLAN")).isNull();
		assertThat(routing.budgetFor("ANTHROPIC")).isEqualByComparingTo(new BigDecimal("200"));
		// 비워 둔 한도는 한도 없음
		assertThat(routing.budgetFor("OPENAI")).isNull();
		assertThat(routing.prices()).isEqualTo("gpt-test=2/8");
		assertThat(anthropic.model()).isEqualTo("claude-opus-5-5");
		assertThat(anthropic.effortFor("PLAN")).isEqualTo("high");
		assertThat(anthropic.effortFor("COPY")).isEqualTo("low");
		assertThat(anthropic.effortFor("REVIEW")).isEqualTo("low");
		assertThat(anthropic.streams("COPY")).isTrue();
		assertThat(anthropic.streams("PLAN")).isFalse();
		assertThat(anthropic.maxTokens()).isEqualTo(16000);
		// OpenAI·자체 GPU의 모델 이름은 기본값이 없다
		assertThat(openAi.baseUrl()).isEqualTo("https://api.openai.com/v1");
		assertThat(openAi.model()).isNullOrEmpty();
		assertThat(gpu.model()).isNullOrEmpty();
		assertThat(gpu.images()).isFalse();
		assertThat(gpu.jsonMode()).isFalse();
	}
}
