package app.adcheck.platform.ai;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import app.adcheck.shared.domain.ai.LlmUsage;

/** HTTP 전송·일시 장애 재시도와 응답 변환을 맡는다. */
final class ChatHttpTransport {
	// 분리 전과 같은 로그 이름을 유지한다.
	private static final Logger log = LoggerFactory.getLogger(ChatLlmClient.class);
	private final ChatLlmClient.Provider provider;
	private final RestClient http;
	private final ChatRequestBody.Wire wire;
	/** 응답에 비용이 없을 때 단가표로 계산한다. 없으면(기존 경로) 계산하지 않는다 */
	private final ModelPrices prices;

	ChatHttpTransport(RestClient.Builder builder, ChatProviderSettings settings) {
		this(builder, settings.provider(), settings.baseUrl(), settings.timeout(), ChatRequestBody.Wire.BASIC, null);
	}

	/** 단계별 경로의 OpenAI·자체 GPU: 주소·본문 옵션·단가표를 직접 받는다 */
	ChatHttpTransport(RestClient.Builder builder, ChatLlmClient.Provider provider, String baseUrl, Duration timeout,
			ChatRequestBody.Wire wire, ModelPrices prices) {
		this.provider = provider;
		this.wire = wire;
		this.prices = prices;
		var factory = new JdkClientHttpRequestFactory(HttpClient.newHttpClient());
		factory.setReadTimeout(timeout);
		this.http = builder.clone().baseUrl(baseUrl).requestFactory(factory).build();
	}

    LlmResult once(LlmCall call, String model, String apiKey) {
		Map<String, Object> body = ChatRequestBody.create(call, model, provider, wire);

		long start = System.currentTimeMillis();
		JsonNode res = send(body, 0, apiKey);
		long ms = System.currentTimeMillis() - start;

        try {
            return result(call, model, res, ms, apiKey);
        } catch (LlmException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new LlmException(LlmException.Kind.BAD_RESPONSE, provider.label() + " 응답을 읽지 못했습니다");
        }
    }

    private LlmResult result(LlmCall call, String model, JsonNode res, long ms, String apiKey) {
		String text = res.path("choices").path(0).path("message").path("content").asString("");
		JsonNode usage = res.path("usage");
		String answered = withoutKey(res.path("model").asString(model), apiKey);
		int prompt = usage.path("prompt_tokens").asInt(0);
		int completion = usage.path("completion_tokens").asInt(0);
		JsonNode cachedNode = usage.path("prompt_tokens_details").path("cached_tokens");
		Integer cached = cachedNode.isNumber() ? cachedNode.asInt(0) : null;
		BigDecimal cost = usage.hasNonNull("cost") ? new BigDecimal(usage.path("cost").asString("0"))
				: provider == ChatLlmClient.Provider.GEMINI || provider == ChatLlmClient.Provider.GPU ? BigDecimal.ZERO
				: prices != null ? priced(answered, model, prompt, cached == null ? 0 : cached, completion) : null;
		var u = new LlmUsage(call.stage(), answered, prompt, completion,
				usage.path("completion_tokens_details").path("reasoning_tokens").asInt(0), cost, ms, provider.name(), cached);
		log.info("{} stage={} model={} in={} out={} cost={} ms={}", provider.label(), u.stage(), u.model(),
				u.promptTokens(), u.completionTokens(), u.costUsd(), ms);
		// 빈 답도 요금은 나갔을 수 있다: 읽은 토큰·비용을 실패 줄에 남긴다
		if (text.isBlank()) throw LlmException.spent(LlmException.Kind.BAD_RESPONSE, "빈 응답 (" + model + ")", u);
		return new LlmResult(withoutKey(text, apiKey), u);
	}

	/** 입력 토큰 수에는 캐시에서 읽은 것이 들어 있다. 응답의 모델 이름으로 찾고, 없으면 청한 이름으로 찾는다 */
	private BigDecimal priced(String answered, String asked, int prompt, int cached, int completion) {
		BigDecimal cost = prices.cost(answered, Math.max(0, prompt - cached), cached, 0, completion);
		return cost != null ? cost : prices.cost(asked, Math.max(0, prompt - cached), cached, 0, completion);
	}

    private static String withoutKey(String text, String apiKey) {
        return apiKey == null || apiKey.isBlank() ? text : text.replace(apiKey, "[비공개]");
    }

	private JsonNode send(Map<String, Object> body, int attempt, String apiKey) {
		try {
			var request = http.post().uri("/chat/completions");
			// 키 없이 열려 있는 자체 GPU 서버에는 인증 헤더를 보내지 않는다
			if (provider != ChatLlmClient.Provider.GPU || (apiKey != null && !apiKey.isBlank())) {
				request = request.header("Authorization", (provider == ChatLlmClient.Provider.FAL ? "Key " : "Bearer ") + apiKey);
			}
			return request.body(body)
					.retrieve()
					.body(JsonNode.class);
		} catch (RestClientResponseException e) {
			int code = e.getStatusCode().value();
			LlmException.Kind kind = switch (code) {
				case 401, 403 -> LlmException.Kind.AUTH;
				case 402 -> LlmException.Kind.INSUFFICIENT_CREDIT;
				case 429 -> LlmException.Kind.RATE_LIMIT;
				case 400, 404, 422 -> LlmException.Kind.BAD_RESPONSE;
				default -> LlmException.Kind.UNAVAILABLE;
			};
			// 한도 초과(429)는 기다려도 잘 풀리지 않으므로 바로 예비 모델로 넘긴다. 일시 장애(5xx)만 한 번 더 부른다
			if (kind == LlmException.Kind.UNAVAILABLE && attempt < 1) {
				sleep(1500);
				return send(body, attempt + 1, apiKey);
			}
			throw new LlmException(kind, provider.label() + " 오류 " + code);
		} catch (ResourceAccessException e) {
			if (attempt < 1) {
				sleep(1500);
				return send(body, attempt + 1, apiKey);
			}
			throw new LlmException(LlmException.Kind.UNAVAILABLE, provider.label() + " 연결 실패");
        } catch (RestClientException e) {
            throw new LlmException(LlmException.Kind.BAD_RESPONSE, provider.label() + " 응답을 읽지 못했습니다");
        }
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
