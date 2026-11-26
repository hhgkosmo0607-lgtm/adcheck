package app.briefly.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.platform.config.GpuProperties;
import app.briefly.platform.config.OpenAiProperties;
import app.briefly.shared.domain.ai.Stage;

/** 단계별 경로의 OpenAI·자체 GPU: 기존 chat/completions 요청에 스키마·JSON 모드·비용 계산이 얹히는지. 로컬 가짜 서버. */
class ChatRoutedProviderTest {
	record Seen(String auth, JsonNode body) {
	}

	HttpServer server;
	String base;
	final List<Seen> seen = new ArrayList<>();
	final JsonMapper mapper = JsonMapper.builder().build();
	final LlmSchema shape = new LlmSchema("page_review", LlmSchema.object(LlmSchema.fields("findings", LlmSchema.array(LlmSchema.string()))));
	String usage = "{\"prompt_tokens\":1000,\"completion_tokens\":200,\"prompt_tokens_details\":{\"cached_tokens\":400}}";

	@BeforeEach
	void start() throws Exception {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/chat/completions", ex -> {
			JsonNode body = mapper.readTree(ex.getRequestBody().readAllBytes());
			seen.add(new Seen(ex.getRequestHeaders().getFirst("Authorization"), body));
			byte[] bytes = ("{\"model\":\"" + body.path("model").asString() + "\",\"choices\":[{\"message\":{\"content\":\"{}\"}}],\"usage\":"
					+ usage + "}").getBytes(StandardCharsets.UTF_8);
			ex.getResponseHeaders().add("Content-Type", "application/json");
			ex.sendResponseHeaders(200, bytes.length);
			ex.getResponseBody().write(bytes);
			ex.close();
		});
		server.start();
		base = "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	@Test
	void openAiSendsTheSchemaAsStructuredOutputAndPricesTheCall() {
		var props = new OpenAiProperties("test-openai-key", base, "gpt-test", Duration.ofSeconds(5), true, true);
		var openAi = ChatRoutedProvider.openAi(RestClient.builder(), props, new ModelPrices("gpt-test=2/8/0.5"));
		assertThat(openAi.configured()).isTrue();
		assertThat(openAi.images()).isTrue();

		var result = openAi.complete(new LlmCall(Stage.REVIEW, "지시문", "글", true, 0.0).withSchema(shape), openAi.defaultModel());
		openAi.complete(LlmCall.json(Stage.PHOTO, "지시문", "글"), "gpt-other");

		assertThat(seen.get(0).auth()).isEqualTo("Bearer test-openai-key");
		JsonNode format = seen.get(0).body().path("response_format");
		assertThat(format.path("type").asString()).isEqualTo("json_schema");
		assertThat(format.path("json_schema").path("name").asString()).isEqualTo("page_review");
		assertThat(format.path("json_schema").path("strict").asBoolean()).isTrue();
		assertThat(format.path("json_schema").path("schema").path("properties").path("findings").path("type").asString()).isEqualTo("array");
		// 스키마가 없으면 지금처럼 JSON 모드
		assertThat(seen.get(1).body().path("response_format").path("type").asString()).isEqualTo("json_object");
		assertThat(seen.get(1).body().path("model").asString()).isEqualTo("gpt-other");

		assertThat(result.usage().provider()).isEqualTo("OPENAI");
		assertThat(result.usage().cacheReadTokens()).isEqualTo(400);
		// 새 입력 600 × 2 + 캐시 읽기 400 × 0.5 + 출력 200 × 8 = 3000 (100만 분의 1 달러)
		assertThat(result.usage().costUsd()).isEqualByComparingTo("0.003");
	}

	@Test
	void openAiCostIsUnknownWithoutAPriceAndProviderWithoutAModelIsNotConfigured() {
		var priced = ChatRoutedProvider.openAi(RestClient.builder(),
				new OpenAiProperties("test-openai-key", base, "gpt-test", Duration.ofSeconds(5), true, false), new ModelPrices(null));
		// 단가를 모르면 비용을 지어내지 않는다
		assertThat(priced.complete(LlmCall.json(Stage.REVIEW, "s", "u"), "gpt-test").usage().costUsd()).isNull();
		// temperature를 받지 않는 모델이면 설정으로 뺀다
		assertThat(seen.getFirst().body().has("temperature")).isFalse();

		var noModel = ChatRoutedProvider.openAi(RestClient.builder(),
				new OpenAiProperties("test-openai-key", base, " ", Duration.ofSeconds(5), true, true), new ModelPrices(null));
		assertThat(noModel.configured()).isFalse();
		assertThat(noModel.missing()).isEqualTo("OPENAI_MODEL");
		var noKey = ChatRoutedProvider.openAi(RestClient.builder(),
				new OpenAiProperties("", base, "gpt-test", Duration.ofSeconds(5), true, true), new ModelPrices(null));
		assertThat(noKey.missing()).isEqualTo("OPENAI_API_KEY");
	}

	@Test
	void gpuTakesPlainTextByDefaultCostsNothingAndNeedsNoKey() {
		usage = "{\"prompt_tokens\":900,\"completion_tokens\":300}";
		var plain = ChatRoutedProvider.gpu(RestClient.builder(),
				new GpuProperties(base, "", "coder-test", Duration.ofSeconds(5), false, false, true), new ModelPrices(null));
		assertThat(plain.images()).isFalse();
		var result = plain.complete(new LlmCall(Stage.SPECS, "지시문", "글", true, 0.0).withSchema(shape), plain.defaultModel());

		// JSON 모드를 모르는 서버: response_format 없이 글로 받는다 (호출한 쪽이 LlmJson으로 꺼낸다)
		assertThat(seen.getFirst().body().has("response_format")).isFalse();
		assertThat(seen.getFirst().body().path("model").asString()).isEqualTo("coder-test");
		assertThat(seen.getFirst().auth()).isNull();
		// 자체 GPU는 비용 0, 토큰은 남긴다
		assertThat(result.usage().costUsd()).isZero();
		assertThat(result.usage().promptTokens()).isEqualTo(900);
		assertThat(result.usage().provider()).isEqualTo("GPU");
		assertThat(result.usage().cacheReadTokens()).isNull();

		var jsonMode = ChatRoutedProvider.gpu(RestClient.builder(),
				new GpuProperties(base, "test-gpu-key", "coder-test", Duration.ofSeconds(5), true, true, true), new ModelPrices(null));
		jsonMode.complete(new LlmCall(Stage.SPECS, "지시문", "글", true, 0.0).withSchema(shape), "coder-test");
		assertThat(seen.get(1).body().path("response_format").path("type").asString()).isEqualTo("json_object");
		assertThat(seen.get(1).auth()).isEqualTo("Bearer test-gpu-key");
		assertThat(jsonMode.images()).isTrue();

		assertThat(ChatRoutedProvider.gpu(RestClient.builder(),
				new GpuProperties(base, "k", "", Duration.ofSeconds(5), false, false, true), new ModelPrices(null)).missing()).isEqualTo("GPU_LLM_MODEL");
		assertThat(ChatRoutedProvider.gpu(RestClient.builder(),
				new GpuProperties("", "k", "m", Duration.ofSeconds(5), false, false, true), new ModelPrices(null)).missing()).isEqualTo("GPU_LLM_BASE_URL");
	}
}
