package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.platform.config.GeminiProperties;
import app.adcheck.platform.config.LlmProperties;
import app.adcheck.platform.config.OpenRouterProperties;

/** AI 요청 모양(인증 헤더·본문)과 예비 모델 전환. fal.ai·Gemini 대신 로컬 가짜 서버. */
class ChatLlmClientTest {

	record Seen(String auth, JsonNode body) {
	}

	HttpServer server;
	final List<Seen> seen = new ArrayList<>();
	final JsonMapper mapper = JsonMapper.builder().build();

	@AfterEach
	void stop() {
		if (server != null) server.stop(0);
	}

	@Test
	void reasoningTokensArePartOfCompletion() throws Exception {
		var client = client(model -> new Object[] {200,
			"{\"model\":\"test\",\"choices\":[{\"message\":{\"content\":\"{}\"}}],"
			+ "\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":100,\"completion_tokens_details\":{\"reasoning_tokens\":60}}}"});
		var usage = client.complete(LlmCall.json(Stage.COPY, "sys", "user")).usage();
		assertThat(usage.completionTokens()).isEqualTo(100);
		assertThat(usage.reasoningTokens()).isEqualTo(60);
	}

	@Test
	void missingReasoningAndOldJsonDefaultToZero() throws Exception {
		var client = client(model -> new Object[] {200, ok("{}", model)});
		assertThat(client.complete(LlmCall.json(Stage.REVIEW, "sys", "user")).usage().reasoningTokens()).isZero();
		var old = mapper.readValue("{\"stage\":\"COPY\",\"model\":\"old\",\"promptTokens\":1,\"completionTokens\":2,\"costUsd\":0,\"durationMs\":3}",
			app.adcheck.shared.domain.ai.LlmUsage.class);
		assertThat(old.reasoningTokens()).isZero();
		assertThat(old.completionTokens()).isEqualTo(2);
	}

	@Test
	void sendsKeyHeaderModelAndJsonFormat() throws Exception {
		var client = client(model -> new Object[] { 200, ok("{\"issues\":[]}", model) });
		var r = client.complete(LlmCall.json(Stage.REVIEW, "sys", "user"));

		assertThat(r.text()).isEqualTo("{\"issues\":[]}");
		assertThat(r.usage().model()).isEqualTo("openai/gpt-6.1-sol");
		assertThat(r.usage().promptTokens()).isEqualTo(12);
		assertThat(seen).singleElement().satisfies(s -> {
			assertThat(s.auth()).isEqualTo("Key test-fal-key");
			assertThat(s.body().path("model").asString()).isEqualTo("openai/gpt-6.1-sol");
			assertThat(s.body().path("response_format").path("type").asString()).isEqualTo("json_object");
			assertThat(s.body().path("messages").path(0).path("role").asString()).isEqualTo("system");
		});
	}

	@Test
	void fallsBackToOtherCompanyWhenPrimaryFails() throws Exception {
		var client = client(model -> model.startsWith("openai/")
				? new Object[] { 503, "{\"detail\":\"down\"}" }
				: new Object[] { 200, ok("{\"issues\":[]}", model) });
		var r = client.complete(LlmCall.json(Stage.REVIEW, "sys", "user"));
		assertThat(r.usage().model()).isEqualTo("google/gemini-3.8-flash");
		// 주 모델 2번(1회 재시도) + 예비 모델 1번
		assertThat(seen).extracting(s -> s.body().path("model").asString())
				.containsExactly("openai/gpt-6.1-sol", "openai/gpt-6.1-sol", "google/gemini-3.8-flash");
	}

	@Test
	void earlierFailedCandidateTravelsWithTheFallbackAnswer() throws Exception {
		var client = client(model -> model.startsWith("openai/")
				? new Object[] { 503, "{\"detail\":\"down\"}" }
				: new Object[] { 200, ok("{}", model) });
		var r = client.complete(LlmCall.json(Stage.REVIEW, "sys", "user"));
		assertThat(r.failed()).singleElement().satisfies(u -> {
			assertThat(u.stage()).isEqualTo(Stage.REVIEW);
			assertThat(u.model()).isEqualTo("failed:openai/gpt-6.1-sol");
			assertThat(u.promptTokens()).isZero();
			assertThat(u.completionTokens()).isZero();
			// HTTP 오류는 청구 금액을 모른다
			assertThat(u.costUsd()).isNull();
			assertThat(u.provider()).isEqualTo("FAL");
		});
		assertThat(r.usages()).extracting(LlmUsage::model).containsExactly("failed:openai/gpt-6.1-sol", "google/gemini-3.8-flash");
	}

	@Test
	void whenEveryCandidateFailsTheExceptionCarriesARowPerAttemptAcrossTheBusyRetry() throws Exception {
		var client = client(model -> new Object[] { 503, "{}" }, "gemini");
		client.pause = d -> {};
		assertThatThrownBy(() -> client.completeRecorded(LlmCall.json(Stage.COPY, "sys", "user"))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).usages()).extracting(LlmUsage::model, LlmUsage::provider).containsExactly(
						org.assertj.core.groups.Tuple.tuple("failed:gemini-test-flash", "GEMINI"),
						org.assertj.core.groups.Tuple.tuple("failed:gemini-test-lite", "GEMINI"),
						org.assertj.core.groups.Tuple.tuple("failed:gemini-test-flash", "GEMINI"),
						org.assertj.core.groups.Tuple.tuple("failed:gemini-test-lite", "GEMINI")));
	}

	@Test
	void failureThatStopsAtTheFirstCandidateKeepsItsModelInTheRow() throws Exception {
		var client = client(model -> new Object[] { 401, "{}" });
		assertThatThrownBy(() -> client.completeRecorded(LlmCall.json(Stage.REVIEW, "sys", "user"))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).usages()).extracting(LlmUsage::model)
						.containsExactly("failed:openai/gpt-6.1-sol"));
	}

	@Test
	void authErrorDoesNotTryFallbackAndHidesKey() throws Exception {
		var client = client(model -> new Object[] { 401, "{\"detail\":\"Authentication is required\"}" });
		assertThatThrownBy(() -> client.complete(LlmCall.json(Stage.REVIEW, "sys", "user")))
				.isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).kind()).isEqualTo(LlmException.Kind.AUTH))
				.hasMessageNotContaining("test-fal-key");
		assertThat(seen).hasSize(1);
	}

	@Test
	void geminiUsesBearerKeyAndItsOwnModelsForEveryStage() throws Exception {
		var client = client(model -> model.equals("gemini-test-flash")
				? new Object[] { 503, "{}" }
				: new Object[] { 200, ok("{\"issues\":[]}", model) }, "gemini");
		assertThat(client.provider()).isEqualTo(ChatLlmClient.Provider.GEMINI);
		var r = client.complete(LlmCall.json(Stage.COPY, "sys", "user"));
		assertThat(r.usage().model()).isEqualTo("gemini-test-lite");
		assertThat(r.usage().costUsd()).isZero();
		assertThat(seen).extracting(Seen::auth).containsOnly("Bearer test-gemini-key");
		assertThat(seen).extracting(x -> x.body().path("model").asString())
				.containsExactly("gemini-test-flash", "gemini-test-flash", "gemini-test-lite");
	}

	@Test
	void geminiShortStagesTryTheLightModelFirstAndFallBackToTheMainOne() throws Exception {
		var client = client(model -> model.equals("gemini-test-lite")
				? new Object[] { 429, "{\"error\":{\"message\":\"You exceeded your current quota\"}}" }
				: new Object[] { 200, ok("{}", model) }, "gemini");
		assertThat(client.describe()).contains("짧은 단계");
		assertThat(client.complete(LlmCall.json(Stage.PHOTO_KIND, "sys", "user")).usage().model()).isEqualTo("gemini-test-flash");
		assertThat(client.complete(LlmCall.json(Stage.COPY, "sys", "user")).usage().model()).isEqualTo("gemini-test-flash");
		// 짧은 단계는 가벼운 모델 먼저(한도라 실패) → 주 모델. 글 단계는 주 모델부터
		assertThat(seen).extracting(x -> x.body().path("model").asString())
				.containsExactly("gemini-test-lite", "gemini-test-flash", "gemini-test-flash");
	}

	@Test
	void whenEveryModelIsBusyItWaitsOnceAndTriesAgain() throws Exception {
		var calls = new java.util.concurrent.atomic.AtomicInteger();
		var client = client(model -> calls.incrementAndGet() <= 4
				? new Object[] { 503, "{}" }
				: new Object[] { 200, ok("{}", model) }, "gemini");
		var waits = new ArrayList<Duration>();
		client.pause = waits::add;
		assertThat(client.complete(LlmCall.json(Stage.COPY, "sys", "user")).usage().model()).isEqualTo("gemini-test-flash");
		assertThat(waits).containsExactly(ChatLlmClient.BUSY_WAIT);
		// 한도(429)는 쉬어도 풀리지 않으니 기다리지 않는다
		seen.clear();
		var quota = client(model -> new Object[] { 429, "{\"error\":{\"message\":\"You exceeded your current quota\"}}" }, "gemini");
		var none = new ArrayList<Duration>();
		quota.pause = none::add;
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> quota.complete(LlmCall.json(Stage.COPY, "sys", "user")))
				.isInstanceOf(LlmException.class);
		assertThat(none).isEmpty();
	}

	@Test
	void busyModelIsSkippedForAWhile() throws Exception {
		var client = client(model -> model.equals("gemini-test-flash")
				? new Object[] { 503, "{}" }
				: new Object[] { 200, ok("{}", model) }, "gemini");
		client.complete(LlmCall.json(Stage.PLAN, "sys", "user"));
		client.complete(LlmCall.json(Stage.COPY, "sys", "user"));
		// 첫 호출: 503 두 번(한 번 더 시도) → 예비. 다음 단계: 바쁜 모델은 건너뛰고 바로 예비
		assertThat(seen).extracting(x -> x.body().path("model").asString())
				.containsExactly("gemini-test-flash", "gemini-test-flash", "gemini-test-lite", "gemini-test-lite");
	}

	@Test
	void quotaExceededModelIsSkippedWithoutWaiting() throws Exception {
		var client = client(model -> model.equals("gemini-test-flash")
				? new Object[] { 429, "{\"error\":{\"message\":\"You exceeded your current quota\"}}" }
				: new Object[] { 200, ok("{}", model) }, "gemini");
		long start = System.currentTimeMillis();
		client.complete(LlmCall.json(Stage.COPY, "sys", "user"));
		client.complete(LlmCall.json(Stage.REVIEW, "sys", "user"));
		// 첫 호출: 한도 초과 모델 1번(기다리지 않음) → 예비. 두 번째 호출: 한도 초과 모델은 건너뜀
		assertThat(seen).extracting(x -> x.body().path("model").asString())
				.containsExactly("gemini-test-flash", "gemini-test-lite", "gemini-test-lite");
		assertThat(System.currentTimeMillis() - start).isLessThan(3000);
	}

	@Test
	void autoPicksTheProviderThatHasAKey() {
		var noFal = new AdcheckProperties.Fal("x", null, "BASIC", Duration.ofSeconds(1));
		var withFal = new AdcheckProperties.Fal("x", "fal-key", "BASIC", Duration.ofSeconds(1));
		var noOr = new OpenRouterProperties(null, "z", Duration.ofSeconds(1));
		var withOr = new OpenRouterProperties("or-key", "z", Duration.ofSeconds(1));
		var gem = new GeminiProperties("g", "y", "m", "f", Duration.ofSeconds(1));
		var noGem = new GeminiProperties(null, "y", "m", "f", Duration.ofSeconds(1));
		assertThat(ChatLlmClient.choose("auto", noFal, noOr, gem)).isEqualTo(ChatLlmClient.Provider.GEMINI);
		assertThat(ChatLlmClient.choose("auto", withFal, withOr, gem)).isEqualTo(ChatLlmClient.Provider.FAL);
		assertThat(ChatLlmClient.choose("auto", noFal, withOr, gem)).isEqualTo(ChatLlmClient.Provider.OPENROUTER);
		assertThat(ChatLlmClient.choose("gemini", withFal, withOr, noGem)).isEqualTo(ChatLlmClient.Provider.GEMINI);
	}

	@Test
	void openRouterUsesBearerKeyAndAsksForCost() throws Exception {
		var client = client(model -> new Object[] { 200, ok("{}", model) }, "openrouter");
		var r = client.complete(LlmCall.json(Stage.COPY, "sys", "user"));
		// 모델을 정하지 않으면 fal과 같은 모델 설정표의 배정
		assertThat(r.usage().model()).isEqualTo("anthropic/claude-sonnet-5.5");
		assertThat(seen).singleElement().satisfies(s -> {
			assertThat(s.auth()).isEqualTo("Bearer test-openrouter-key");
			assertThat(s.body().path("usage").path("include").asBoolean()).isTrue();
		});
	}

	/** 빈 답이어도 요금은 나갔다: 응답의 토큰·비용을 실패 줄에 남긴다 */
	@Test
	void blankAnswerKeepsItsTokensAndCostInTheFailedRow() throws Exception {
		var client = client(model -> new Object[] { 200, "{\"model\":\"" + model + "\",\"choices\":[{\"message\":{\"content\":\"  \"}}],"
				+ "\"usage\":{\"prompt_tokens\":30,\"completion_tokens\":7,\"cost\":0.004}}" }, "openrouter");
		assertThatThrownBy(() -> client.completeRecorded(LlmCall.json(Stage.COPY, "sys", "user"))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).usages()).hasSize(2).allSatisfy(u -> {
					assertThat(u.model()).startsWith("failed:");
					assertThat(u.provider()).isEqualTo("OPENROUTER");
					assertThat(u.promptTokens()).isEqualTo(30);
					assertThat(u.completionTokens()).isEqualTo(7);
					assertThat(u.costUsd()).isEqualByComparingTo("0.004");
				}));
	}

	@Test
	void oneModelForEveryStageWithItsOwnFallback() throws Exception {
		var llm = new LlmProperties("openrouter", "anthropic/claude-haiku-5.5", "google/gemini-3.8-flash", null);
		var client = client(model -> model.startsWith("anthropic/")
				? new Object[] { 503, "{}" }
				: new Object[] { 200, ok("{}", model) }, llm);
		assertThat(client.describe()).contains("모든 단계 anthropic/claude-haiku-5.5", "예비 google/gemini-3.8-flash");
		client.complete(LlmCall.json(Stage.REVIEW, "sys", "user"));
		// 모델 설정표의 검수 모델(gpt-6.1-sol)이 아니라 정해 둔 모델 → 예비
		assertThat(seen).extracting(x -> x.body().path("model").asString())
				.containsExactly("anthropic/claude-haiku-5.5", "anthropic/claude-haiku-5.5", "google/gemini-3.8-flash");
	}

	@Test
	void stageOverrideWinsOverTheAllStagesModel() throws Exception {
		var llm = new LlmProperties("fal", "anthropic/claude-haiku-5.5", null, Map.of("copy", "anthropic/claude-sonnet-5.5"));
		var client = client(model -> new Object[] { 200, ok("{}", model) }, llm);
		assertThat(client.complete(LlmCall.json(Stage.COPY, "sys", "user")).usage().model()).isEqualTo("anthropic/claude-sonnet-5.5");
		assertThat(client.complete(LlmCall.json(Stage.PLAN, "sys", "user")).usage().model()).isEqualTo("anthropic/claude-haiku-5.5");
	}

	@Test
	void geminiModelCanBeChangedWithoutTouchingGeminiSettings() throws Exception {
		var client = client(model -> new Object[] { 200, ok("{}", model) }, new LlmProperties("gemini", "gemini-test-pro", null, null));
		assertThat(client.complete(LlmCall.json(Stage.PHOTO, "sys", "user")).usage().model()).isEqualTo("gemini-test-pro");
		assertThat(seen).extracting(Seen::auth).containsOnly("Bearer test-gemini-key");
	}

	private String ok(String content, String model) {
		return mapper.writeValueAsString(Map.of("model", model,
				"choices", List.of(Map.of("message", Map.of("role", "assistant", "content", content))),
				"usage", Map.of("prompt_tokens", 12, "completion_tokens", 5)));
	}

	private ChatLlmClient client(Function<String, Object[]> respond) throws IOException {
		return client(respond, "fal");
	}

	private ChatLlmClient client(Function<String, Object[]> respond, String provider) throws IOException {
		return client(respond, new LlmProperties(provider, null, null, null));
	}

	private ChatLlmClient client(Function<String, Object[]> respond, LlmProperties llm) throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/chat/completions", (HttpExchange ex) -> {
			JsonNode body = mapper.readTree(ex.getRequestBody().readAllBytes());
			seen.add(new Seen(ex.getRequestHeaders().getFirst("Authorization"), body));
			Object[] out = respond.apply(body.path("model").asString());
			byte[] bytes = ((String) out[1]).getBytes(StandardCharsets.UTF_8);
			ex.getResponseHeaders().add("Content-Type", "application/json");
			ex.sendResponseHeaders((int) out[0], bytes.length);
			ex.getResponseBody().write(bytes);
			ex.close();
		});
		server.start();
		String base = "http://127.0.0.1:" + server.getAddress().getPort();
		var props = new AdcheckProperties(null, null, null, null,
				new AdcheckProperties.Fal(base, "test-fal-key", "BASIC", Duration.ofSeconds(5)), null, null, null, null);
		var gemini = new GeminiProperties("test-gemini-key", base, "gemini-test-flash", "gemini-test-lite", Duration.ofSeconds(5));
		var openrouter = new OpenRouterProperties("test-openrouter-key", base, Duration.ofSeconds(5));
		return new ChatLlmClient(RestClient.builder(), new FixedModels(), props, openrouter, gemini, llm);
	}

	/** DB 없이 V1__init.sql과 같은 시작용 배정을 쓴다. */
	static class FixedModels extends ModelConfig {
		FixedModels() {
			super(null);
		}

		@Override
		public Models get(app.adcheck.shared.domain.ai.Stage stage, String tier) {
			return switch (stage) {
				case BRIEF -> new Models("google/gemini-3.5-flash-lite", "openai/gpt-6-luna");
				case PLAN, COPY -> new Models("anthropic/claude-sonnet-5.5", "google/gemini-3.8-flash");
				case REVIEW -> new Models("openai/gpt-6.1-sol", "google/gemini-3.8-flash");
				case PHOTO, PHOTO_KIND, FACTS, MATERIALS, REVIEWS, SPECS -> new Models("google/gemini-3.8-flash", "openai/gpt-6.1-sol");
				case DESIGN -> new Models("anthropic/claude-sonnet-5.5", "google/gemini-3.8-flash");
			};
		}
	}
}
