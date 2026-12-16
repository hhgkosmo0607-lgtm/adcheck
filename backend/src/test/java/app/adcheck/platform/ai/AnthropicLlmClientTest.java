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

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.platform.config.AnthropicProperties;
import app.adcheck.shared.domain.ai.Stage;

/**
 * Claude 어댑터: 요청 본문과 응답·오류 변환. Anthropic 대신 로컬 가짜 서버(ANTHROPIC_BASE_URL 설정)를 부른다.
 * 실제 Claude는 부르지 않는다.
 */
class AnthropicLlmClientTest {
	static final String KEY = "test-claude-key";

	record Seen(String path, String key, JsonNode body) {
	}

	HttpServer server;
	final List<Seen> seen = new ArrayList<>();
	final JsonMapper mapper = JsonMapper.builder().build();
	int status = 200;
	String contentType = "application/json";
	String reply = message("end_turn", "[{\"type\":\"text\",\"text\":\"{\\\"ok\\\":true}\"}]", 100, 50, 0, 0);

	@AfterEach
	void stop() {
		if (server != null) server.stop(0);
	}

	@Test
	void planCallSendsModelEffortCachedSystemAndNoSamplingSettings() throws Exception {
		var result = client().complete(new LlmCall(Stage.PLAN, "지시문", "제품 정보", true, 0.7), "claude-opus-5-5");

		assertThat(result.text()).isEqualTo("{\"ok\":true}");
		assertThat(seen).singleElement().satisfies(s -> {
			assertThat(s.path()).isEqualTo("/v1/messages");
			assertThat(s.key()).isEqualTo(KEY);
			JsonNode body = s.body();
			assertThat(body.path("model").asString()).isEqualTo("claude-opus-5-5");
			assertThat(body.path("max_tokens").asInt()).isEqualTo(16000);
			assertThat(body.path("output_config").path("effort").asString()).isEqualTo("medium");
			// 스키마가 없으면 글로 받는다
			assertThat(body.path("output_config").has("format")).isFalse();
			// claude-opus-5-5에서 400이 되는 것들은 보내지 않는다
			for (String banned : List.of("temperature", "top_p", "top_k", "thinking", "tool_choice", "tools")) {
				assertThat(body.has(banned)).as(banned).isFalse();
			}
			assertThat(body.path("stream").asBoolean(false)).isFalse();
			// 지시문은 앞에 두고 캐시 표시를 건다
			assertThat(body.path("system").size()).isEqualTo(1);
			assertThat(body.path("system").path(0).path("text").asString()).isEqualTo("지시문");
			assertThat(body.path("system").path(0).path("cache_control").path("type").asString()).isEqualTo("ephemeral");
			// 답을 미리 채우는 assistant 메시지는 없다
			assertThat(body.path("messages").size()).isEqualTo(1);
			assertThat(body.path("messages").path(0).path("role").asString()).isEqualTo("user");
			assertThat(body.path("messages").path(0).path("content").asString()).isEqualTo("제품 정보");
		});
	}

	@Test
	void schemaGoesAsStructuredOutput() throws Exception {
		var shape = new LlmSchema("answer", LlmSchema.object(LlmSchema.fields("title", LlmSchema.string(),
				"items", LlmSchema.array(LlmSchema.string()))));
		client().complete(new LlmCall(Stage.REVIEW, "지시문", "글", true, 0.0).withSchema(shape), "claude-opus-5-5");

		JsonNode format = seen.getFirst().body().path("output_config").path("format");
		assertThat(format.path("type").asString()).isEqualTo("json_schema");
		assertThat(format.path("schema").path("type").asString()).isEqualTo("object");
		assertThat(format.path("schema").path("additionalProperties").asBoolean(true)).isFalse();
		assertThat(format.path("schema").path("properties").path("items").path("type").asString()).isEqualTo("array");
		assertThat(format.path("schema").path("required")).extracting(JsonNode::asString).containsExactly("title", "items");
		// 그 밖의 단계의 기본 생각 깊이는 low
		assertThat(seen.getFirst().body().path("output_config").path("effort").asString()).isEqualTo("low");
	}

	@Test
	void longOutputStageIsStreamedAndPutBackTogether() throws Exception {
		contentType = "text/event-stream";
		reply = sse("{\"type\":\"message_start\",\"message\":" + message(null, "[]", 30, 1, 0, 1200) + "}",
				"{\"type\":\"content_block_start\",\"index\":0,\"content_block\":{\"type\":\"text\",\"text\":\"\"}}",
				"{\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"text_delta\",\"text\":\"{\\\"title\\\":\"}}",
				"{\"type\":\"content_block_delta\",\"index\":0,\"delta\":{\"type\":\"text_delta\",\"text\":\"\\\"긴 글\\\"}\"}}",
				"{\"type\":\"content_block_stop\",\"index\":0}",
				"{\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"end_turn\",\"stop_sequence\":null},\"usage\":{\"output_tokens\":70}}",
				"{\"type\":\"message_stop\"}");
		var result = client().complete(new LlmCall(Stage.COPY, "지시문", "글감", true, 0.6), "claude-opus-5-5");

		assertThat(result.text()).isEqualTo("{\"title\":\"긴 글\"}");
		assertThat(result.usage().completionTokens()).isEqualTo(70);
		assertThat(result.usage().cacheReadTokens()).isEqualTo(1200);
		JsonNode body = seen.getFirst().body();
		assertThat(body.path("stream").asBoolean()).isTrue();
		assertThat(body.path("max_tokens").asInt()).isEqualTo(32000);
		assertThat(body.path("output_config").path("effort").asString()).isEqualTo("low");
		assertThat(body.has("temperature")).isFalse();
	}

	@Test
	void imagesGoBeforeTheText() throws Exception {
		var call = new LlmCall(Stage.PHOTO, "지시문", "사진 고르기", true, 0.2, List.of(new LlmImage(new byte[] {1, 2, 3}, "image/jpeg")));
		client().complete(call, "claude-haiku-5-5");

		JsonNode content = seen.getFirst().body().path("messages").path(0).path("content");
		assertThat(seen.getFirst().body().path("model").asString()).isEqualTo("claude-haiku-5-5");
		assertThat(content.path(0).path("type").asString()).isEqualTo("image");
		assertThat(content.path(0).path("source").path("type").asString()).isEqualTo("base64");
		assertThat(content.path(0).path("source").path("media_type").asString()).isEqualTo("image/jpeg");
		assertThat(content.path(0).path("source").path("data").asString()).isEqualTo("AQID");
		assertThat(content.path(1).path("text").asString()).isEqualTo("사진 고르기");
	}

	@Test
	void usageCountsCacheTokensAndCostComesFromThePriceTable() throws Exception {
		reply = message("end_turn", "[{\"type\":\"thinking\",\"thinking\":\"\",\"signature\":\"s\"},{\"type\":\"text\",\"text\":\"답\"}]",
				100, 50, 400, 2000);
		var usage = client().complete(new LlmCall(Stage.PLAN, "지시문", "글", false, 0.5), "claude-opus-5-5").usage();

		assertThat(usage.provider()).isEqualTo("ANTHROPIC");
		assertThat(usage.model()).isEqualTo("claude-opus-5-5");
		// 입력 = 새로 읽은 100 + 캐시에 쓴 400 + 캐시에서 읽은 2000
		assertThat(usage.promptTokens()).isEqualTo(2500);
		assertThat(usage.completionTokens()).isEqualTo(50);
		assertThat(usage.cacheReadTokens()).isEqualTo(2000);
		assertThat(usage.costUsd()).isEqualByComparingTo("0.0038");
	}

	@Test
	void refusalIsNotReadAndBecomesRefused() throws Exception {
		reply = message("refusal", "[{\"type\":\"text\",\"text\":\"읽으면 안 되는 내용\"}]", 10, 3, 0, 0);
		assertThatThrownBy(() -> client().complete(new LlmCall(Stage.PLAN, "s", "u", true, 0), "claude-opus-5-5"))
				.isInstanceOf(LlmException.class)
				.satisfies(e -> {
					assertThat(((LlmException) e).kind()).isEqualTo(LlmException.Kind.REFUSED);
					// 같은 모델에 다시 묻지 않는다 (작업 재시도 대상이 아니다)
					assertThat(((LlmException) e).temporary()).isFalse();
					// 요금이 나간 답이므로 실패 줄에 토큰과 청구액이 남는다
					var row = ((LlmException) e).usage(Stage.PLAN, "claude-opus-5-5", "ANTHROPIC", 1);
					assertThat(row.promptTokens()).isEqualTo(10);
					assertThat(row.completionTokens()).isEqualTo(3);
					assertThat(row.costUsd()).isNotNull();
				})
				.hasMessageNotContaining("읽으면 안 되는 내용");
	}

	@Test
	void answerCutAtTheTokenLimitIsAFailure() throws Exception {
		reply = message("max_tokens", "[{\"type\":\"text\",\"text\":\"{\\\"title\\\":\\\"잘린\"}]", 10, 16000, 0, 0);
		assertThatThrownBy(() -> client().complete(new LlmCall(Stage.PLAN, "s", "u", true, 0), "claude-opus-5-5"))
				.isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).kind()).isEqualTo(LlmException.Kind.BAD_RESPONSE));
	}

	@ParameterizedTest
	@CsvSource({ "401,authentication_error,AUTH", "403,permission_error,AUTH", "402,billing_error,INSUFFICIENT_CREDIT",
			"429,rate_limit_error,RATE_LIMIT", "500,api_error,UNAVAILABLE", "529,overloaded_error,UNAVAILABLE",
			"400,invalid_request_error,BAD_RESPONSE", "404,not_found_error,BAD_RESPONSE" })
	void httpErrorsBecomeFailureKindsWithoutLeakingTheKey(int code, String type, LlmException.Kind kind) throws Exception {
		status = code;
		reply = "{\"type\":\"error\",\"error\":{\"type\":\"" + type + "\",\"message\":\"key " + KEY + " failed\"}}";
		assertThatThrownBy(() -> client().complete(new LlmCall(Stage.PLAN, "s", "u", true, 0), "claude-opus-5-5"))
				.isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).kind()).isEqualTo(kind))
				.hasMessageNotContaining(KEY);
		assertThat(seen).hasSize(1);
	}

	@Test
	void withoutAKeyItIsNotConfiguredAndNeverCalls() {
		var none = new AnthropicLlmClient(props("", "http://127.0.0.1:1"), new ModelPrices(null));
		assertThat(none.configured()).isFalse();
		assertThat(none.missing()).isEqualTo("ANTHROPIC_API_KEY");
		assertThatThrownBy(() -> none.complete(LlmCall.json(Stage.PLAN, "s", "u"), "claude-opus-5-5"))
				.isInstanceOf(LlmException.class);
	}

	@Test
	void effortCanBeChangedPerStageOrTurnedOff() throws Exception {
		start();
		var custom = new AnthropicProperties(KEY, base(), "claude-opus-5-5", Duration.ofSeconds(5), 16000, 32000, List.of(), 0, "",
				Map.of("copy", "high"));
		var client = new AnthropicLlmClient(custom, new ModelPrices(null));
		client.complete(new LlmCall(Stage.COPY, "s", "u", true, 0), "claude-opus-5-5");
		client.complete(new LlmCall(Stage.REVIEW, "s", "u", true, 0), "claude-opus-5-5");
		assertThat(seen.get(0).body().path("output_config").path("effort").asString()).isEqualTo("high");
		// 스트리밍 단계 목록을 비우면 COPY도 한 번에 받는다
		assertThat(seen.get(0).body().path("stream").asBoolean(false)).isFalse();
		// 기본 깊이를 비우면 output_config를 보내지 않는다
		assertThat(seen.get(1).body().has("output_config")).isFalse();
	}

	private AnthropicLlmClient client() throws IOException {
		start();
		return new AnthropicLlmClient(props(KEY, base()), new ModelPrices(null));
	}

	private static AnthropicProperties props(String key, String base) {
		return new AnthropicProperties(key, base, "claude-opus-5-5", Duration.ofSeconds(5), 16000, 32000, List.of("COPY", "DESIGN"), 0,
				"low", null);
	}

	private String base() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	private void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", ex -> {
			// SDK 3.3.0은 키를 Authorization: Bearer로 보낸다 (x-api-key로 보내는 판이어도 통과하게 둘 다 본다)
			String auth = ex.getRequestHeaders().getFirst("Authorization");
			String sent = ex.getRequestHeaders().getFirst("x-api-key") != null ? ex.getRequestHeaders().getFirst("x-api-key")
					: auth == null ? null : auth.replaceFirst("^Bearer ", "");
			seen.add(new Seen(ex.getRequestURI().getPath(), sent,
					mapper.readTree(ex.getRequestBody().readAllBytes())));
			byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
			ex.getResponseHeaders().add("Content-Type", contentType);
			ex.sendResponseHeaders(status, bytes.length);
			ex.getResponseBody().write(bytes);
			ex.close();
		});
		server.start();
	}

	private static String message(String stop, String content, int in, int out, int cacheWrite, int cacheRead) {
		return "{\"id\":\"msg_test\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-opus-5-5\",\"content\":" + content
				+ ",\"stop_reason\":" + (stop == null ? "null" : "\"" + stop + "\"") + ",\"stop_sequence\":null,\"usage\":{\"input_tokens\":" + in
				+ ",\"output_tokens\":" + out + ",\"cache_creation_input_tokens\":" + cacheWrite + ",\"cache_read_input_tokens\":" + cacheRead + "}}";
	}

	private static String sse(String... events) {
		var out = new StringBuilder();
		for (String event : events) {
			String type = event.substring(event.indexOf("\"type\":\"") + 8, event.indexOf('"', event.indexOf("\"type\":\"") + 8));
			out.append("event: ").append(type).append("\ndata: ").append(event).append("\n\n");
		}
		return out.toString();
	}
}
