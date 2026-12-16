package app.adcheck.platform.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicInvalidDataException;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.NotFoundException;
import com.anthropic.errors.PermissionDeniedException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.errors.UnprocessableEntityException;
import com.anthropic.helpers.MessageAccumulator;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.platform.config.AnthropicProperties;
import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * Claude를 Anthropic 공식 Java SDK(Messages API)로 부른다 (docs/ai-routing.md 4장).
 *
 * <ul>
 * <li>temperature·top_p·top_k, 생각 끄기·생각 예산, 강제 tool_choice, 답 미리 채우기는 보내지 않는다 (claude-opus-5-5에서 400).
 *     생각 깊이는 output_config.effort로만 조절한다</li>
 * <li>호출에 스키마가 있으면 구조화 출력(output_config.format)으로 받고, 없으면 글로 받는다</li>
 * <li>지시문(system)은 고정 부분이라 cache_control을 걸고, 캐시에서 읽은·쓴 토큰을 사용량과 비용에 넣는다</li>
 * <li>답을 읽기 전에 stop_reason을 본다: refusal은 내용을 읽지 않고 REFUSED, max_tokens로 잘린 답은 BAD_RESPONSE</li>
 * <li>키는 로그와 오류 문구에 남기지 않는다 (SDK 오류 문구를 그대로 옮기지 않는다)</li>
 * </ul>
 */
final class AnthropicLlmClient implements RoutedProvider {
	private static final Logger log = LoggerFactory.getLogger(AnthropicLlmClient.class);
	private static final String LABEL = ChatLlmClient.Provider.ANTHROPIC.label();
	private final AnthropicProperties props;
	private final ModelPrices prices;
	/** 키가 있을 때만 만든다 */
	private final AnthropicClient client;

	AnthropicLlmClient(AnthropicProperties props, ModelPrices prices) {
		this.props = props;
		this.prices = prices;
		this.client = has(props.apiKey()) ? client(props) : null;
	}

	private static AnthropicClient client(AnthropicProperties props) {
		var builder = AnthropicOkHttpClient.builder().apiKey(props.apiKey()).timeout(props.timeout()).maxRetries(props.maxRetries());
		if (has(props.baseUrl())) builder.baseUrl(props.baseUrl().strip());
		return builder.build();
	}

	@Override
	public boolean configured() { return client != null && has(props.model()); }

	@Override
	public String missing() { return client == null ? "ANTHROPIC_API_KEY" : has(props.model()) ? null : "ANTHROPIC_MODEL"; }

	@Override
	public String defaultModel() { return props.model(); }

	@Override
	public boolean images() { return true; }

	@Override
	public LlmResult complete(LlmCall call, String model) {
		if (client == null) throw new LlmException(LlmException.Kind.AUTH, LABEL + " 키가 설정되지 않았습니다 (ANTHROPIC_API_KEY)");
		boolean stream = props.streams(call.stage().name());
		MessageCreateParams params = params(call, model, stream);
		long start = System.currentTimeMillis();
		Message message = send(params, stream);
		return result(call, model, message, System.currentTimeMillis() - start);
	}

	private MessageCreateParams params(LlmCall call, String model, boolean stream) {
		var builder = MessageCreateParams.builder().model(model).maxTokens(stream ? props.streamMaxTokens() : props.maxTokens());
		// 지시문은 호출마다 같은 고정 부분이라 캐시 표시를 건다. 제품마다 바뀌는 내용은 뒤(user)에 온다
		if (has(call.system())) {
			builder.systemOfTextBlockParams(List.of(TextBlockParam.builder().text(call.system())
					.cacheControl(CacheControlEphemeral.builder().build()).build()));
		}
		if (call.images().isEmpty()) {
			builder.addUserMessage(call.user());
		} else {
			var parts = new ArrayList<ContentBlockParam>();
			for (LlmImage image : call.images()) {
				parts.add(ContentBlockParam.ofImage(Base64ImageSource.builder()
						.mediaType(Base64ImageSource.MediaType.of(image.contentType()))
						.data(Base64.getEncoder().encodeToString(image.bytes())).build()));
			}
			parts.add(ContentBlockParam.ofText(call.user()));
			builder.addUserMessageOfContentBlockParams(parts);
		}
		String effort = props.effortFor(call.stage().name());
		if (effort != null || call.schema() != null) {
			var output = OutputConfig.builder();
			if (effort != null) output.effort(OutputConfig.Effort.of(effort));
			if (call.schema() != null) output.format(JsonOutputFormat.builder().schema(schema(call.schema())).build());
			builder.outputConfig(output.build());
		}
		return builder.build();
	}

	private static JsonOutputFormat.Schema schema(LlmSchema shape) {
		var values = new HashMap<String, JsonValue>();
		shape.schema().forEach((key, value) -> values.put(key, JsonValue.from(value)));
		return JsonOutputFormat.Schema.builder().putAllAdditionalProperties(values).build();
	}

	/** 긴 출력은 스트리밍으로 받아 SDK의 MessageAccumulator로 마지막 메시지를 만든다 */
	private Message send(MessageCreateParams params, boolean stream) {
		try {
			if (!stream) return client.messages().create(params);
			MessageAccumulator whole = MessageAccumulator.create();
			try (StreamResponse<RawMessageStreamEvent> events = client.messages().createStreaming(params)) {
				events.stream().forEach(whole::accumulate);
			}
			return whole.message();
		} catch (UnauthorizedException | PermissionDeniedException e) {
			throw new LlmException(LlmException.Kind.AUTH, LABEL + " 오류 " + e.statusCode());
		} catch (RateLimitException e) {
			throw new LlmException(LlmException.Kind.RATE_LIMIT, LABEL + " 오류 " + e.statusCode());
		} catch (BadRequestException | NotFoundException | UnprocessableEntityException e) {
			throw new LlmException(LlmException.Kind.BAD_RESPONSE, LABEL + " 오류 " + e.statusCode());
		} catch (InternalServerException e) {
			throw new LlmException(LlmException.Kind.UNAVAILABLE, LABEL + " 오류 " + e.statusCode());
		} catch (AnthropicServiceException e) {
			// 그 밖의 상태 코드와 스트림 도중 오류
			throw new LlmException(kindOf(e.statusCode()), LABEL + " 오류 " + e.statusCode());
		} catch (AnthropicIoException e) {
			throw new LlmException(LlmException.Kind.UNAVAILABLE, LABEL + " 연결 실패");
		} catch (AnthropicInvalidDataException e) {
			throw new LlmException(LlmException.Kind.BAD_RESPONSE, LABEL + " 응답을 읽지 못했습니다");
		} catch (AnthropicException e) {
			throw new LlmException(LlmException.Kind.UNAVAILABLE, LABEL + " 호출 실패");
		}
	}

	private static LlmException.Kind kindOf(int status) {
		if (status == 402) return LlmException.Kind.INSUFFICIENT_CREDIT;
		if (status == 401 || status == 403) return LlmException.Kind.AUTH;
		if (status == 429) return LlmException.Kind.RATE_LIMIT;
		if (status >= 400 && status < 500) return LlmException.Kind.BAD_RESPONSE;
		return LlmException.Kind.UNAVAILABLE;
	}

	private LlmResult result(LlmCall call, String model, Message message, long ms) {
		var usage = message.usage();
		long cacheRead = usage.cacheReadInputTokens().orElse(0L);
		long cacheWrite = usage.cacheCreationInputTokens().orElse(0L);
		String answered = message.model().asString();
		BigDecimal cost = prices.cost(answered, usage.inputTokens(), cacheRead, cacheWrite, usage.outputTokens());
		if (cost == null) cost = prices.cost(model, usage.inputTokens(), cacheRead, cacheWrite, usage.outputTokens());
		// 입력 토큰 수는 새로 읽은 것 + 캐시에 쓴 것 + 캐시에서 읽은 것
		var recorded = new LlmUsage(call.stage(), answered, (int) (usage.inputTokens() + cacheRead + cacheWrite),
				(int) usage.outputTokens(), 0, cost, ms, ChatLlmClient.Provider.ANTHROPIC.name(), (int) cacheRead);
		var stop = message.stopReason().orElse(null);
		log.info("{} stage={} model={} in={} out={} cacheRead={} cacheWrite={} cost={} stop={} ms={}", LABEL, call.stage(), answered,
				recorded.promptTokens(), recorded.completionTokens(), cacheRead, cacheWrite, cost, stop, ms);
		// 거절한 답은 내용을 읽지 않는다
		if (StopReason.REFUSAL.equals(stop)) {
			throw LlmException.spent(LlmException.Kind.REFUSED, LABEL + "가 답을 거절했습니다 (" + answered + ")", recorded);
		}
		if (StopReason.MAX_TOKENS.equals(stop) || StopReason.MODEL_CONTEXT_WINDOW_EXCEEDED.equals(stop)) {
			throw LlmException.spent(LlmException.Kind.BAD_RESPONSE, LABEL + " 답이 길이 한도에서 잘렸습니다 (" + answered + ")", recorded);
		}
		String text = message.content().stream().flatMap(block -> block.text().stream()).map(block -> block.text())
				.collect(Collectors.joining());
		if (text.isBlank()) throw LlmException.spent(LlmException.Kind.BAD_RESPONSE, "빈 응답 (" + answered + ")", recorded);
		return new LlmResult(text, recorded);
	}

	private static boolean has(String s) {
		return s != null && !s.isBlank();
	}
}
