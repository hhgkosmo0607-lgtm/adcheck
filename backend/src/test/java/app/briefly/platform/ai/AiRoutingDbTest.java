package app.briefly.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.ai.Stage;
import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;

/**
 * V31__ai_routing.sql이 적용된 내장 DB에서: 경로표(등급 GVC), 사용량의 새 칸(제공자·캐시 토큰) 저장·조회·API,
 * 제공자별 지출 합, 그리고 LLM_PROVIDER가 routed가 아닐 때 단계별 경로가 켜지지 않는 것.
 */
@IntegrationTest
class AiRoutingDbTest extends ApiTest {
	@Autowired ModelConfig models;
	@Autowired AiUsageStore usage;
	@Autowired ProviderSpend spend;
	@Autowired ApplicationContext context;

	@Test
	void migrationAddsTheRouteTableForEveryStage() {
		for (Stage stage : Stage.values()) assertThat(models.route(stage).provider()).as(stage.name()).isNotBlank();
		assertThat(models.route(Stage.COPY)).isEqualTo(new ModelConfig.Route("ANTHROPIC", "", "OPENAI", null));
		assertThat(models.route(Stage.REVIEW)).isEqualTo(new ModelConfig.Route("OPENAI", "", "GPU", null));
		assertThat(models.route(Stage.FACTS)).isEqualTo(new ModelConfig.Route("OPENAI", "", "ANTHROPIC", "claude-haiku-5-5"));
		assertThat(models.route(Stage.DESIGN)).isEqualTo(new ModelConfig.Route("GPU", "", "ANTHROPIC", null));
		// 기존 등급의 줄은 그대로다
		assertThat(models.get(Stage.COPY, "BASIC").model()).isEqualTo("anthropic/claude-sonnet-5.5");
	}

	@Test
	void usageKeepsProviderAndCacheTokensThroughStoreAndApi() throws Exception {
		User a = newUser();
		createBrand(a, "경로");
		var user = new UserId(a.id());
		var routed = new LlmUsage(Stage.COPY, "claude-opus-5-5", 2500, 50, 0, new BigDecimal("0.0038"), 20, "ANTHROPIC", 2000);
		var old = new LlmUsage(Stage.REVIEW, "test", 1, 2, null, 3);
		usage.record(user, null, null, null, List.of(routed, old), Outcome.SUCCEEDED);

		var rows = usage.list(user, null, null);
		assertThat(rows).extracting(e -> e.usage().provider()).containsExactlyInAnyOrder("ANTHROPIC", null);
		assertThat(rows).extracting(e -> e.usage().cacheReadTokens()).containsExactlyInAnyOrder(2000, null);

		var api = json(getAs(a, "/api/me/ai-usage").andExpect(status().isOk()));
		assertThat(api.size()).isEqualTo(2);
		var claude = api.path(0).path("provider").isNull() ? api.path(1) : api.path(0);
		var before = api.path(0).path("provider").isNull() ? api.path(0) : api.path(1);
		assertThat(claude.path("provider").asString()).isEqualTo("ANTHROPIC");
		assertThat(claude.path("cacheReadTokens").asInt()).isEqualTo(2000);
		assertThat(claude.path("promptTokens").asInt()).isEqualTo(2500);
		// 새 칸은 모르면 null로 나온다 (예전 기록·가짜 AI)
		assertThat(before.has("provider")).isTrue();
		assertThat(before.path("cacheReadTokens").isNull()).isTrue();
	}

	@Test
	void spendAddsUpEveryUsersCostPerProvider() throws Exception {
		Instant from = Instant.now().minusSeconds(5);
		String name = "TEST_" + System.nanoTime();
		User a = newUser(), b = newUser();
		createBrand(a, "지출 A");
		createBrand(b, "지출 B");
		usage.record(new UserId(a.id()), null, null, null,
				List.of(new LlmUsage(Stage.COPY, "m", 1, 1, 0, new BigDecimal("1.25"), 1, name, null)), Outcome.SUCCEEDED);
		usage.record(new UserId(b.id()), null, null, null,
				List.of(new LlmUsage(Stage.PLAN, "m", 1, 1, 0, new BigDecimal("0.75"), 1, name, null),
						new LlmUsage(Stage.PLAN, "m", 1, 1, 0, null, 1, name, null)), Outcome.FAILED);

		assertThat(spend.since(from).get(name)).isEqualByComparingTo("2");
		assertThat(spend.since(Instant.now().plusSeconds(60))).doesNotContainKey(name);
	}

	@Test
	void routerIsOffUnlessTheProviderSettingIsRouted() {
		assertThat(context.getBeanNamesForType(LlmRouter.class)).isEmpty();
		assertThat(context.getBean(LlmClient.class)).isInstanceOf(ChatLlmClient.class);
	}
}
