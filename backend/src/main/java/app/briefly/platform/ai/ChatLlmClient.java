package app.briefly.platform.ai;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import app.briefly.shared.domain.ai.AiCaller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Fallback;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import app.briefly.platform.config.BrieflyProperties;
import app.briefly.platform.config.GeminiProperties;
import app.briefly.platform.config.LlmProperties;
import app.briefly.platform.config.OpenRouterProperties;

/**
 * AI 호출 흐름. 후보를 차례로 부르고 일시 실패하면 예비 모델로 넘긴다.
 * 단계별 경로(LlmRouter)가 켜지면 그쪽이 LlmClient로 쓰이고, 이 클래스는 사용자 OpenRouter 키 경로만 맡는다 (@Fallback).
 */
@Component
@Fallback
public class ChatLlmClient implements LlmClient {
	public enum Provider {
		FAL("fal.ai"), OPENROUTER("OpenRouter"), GEMINI("Gemini"),
		/** 아래 셋은 단계별 경로(LlmRouter)에서만 쓴다. 이 클래스의 한 제공자 경로는 고르지 않는다 */
		ANTHROPIC("Claude"), OPENAI("OpenAI"), GPU("자체 GPU");

		private final String label;

		Provider(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}
	}

	private static final Logger log = LoggerFactory.getLogger(ChatLlmClient.class);
	private final ChatProviderSettings settings;
	private final ChatModelCandidates candidates;
	private final ChatHttpTransport transport;
	private final UserAiKeys userKeys;
	private final ChatProviderSettings userSettings;
	private final ChatHttpTransport userTransport;
	private final ChatModelCandidates userCandidates;
	private final LlmProperties userModels = new LlmProperties("openrouter", null, null, Map.of());
	/** 모든 후보가 붐빌 때(503) 한 바퀴 더 돌기 전에 쉬는 시간. 하루 한도(429)는 쉬어도 안 풀리므로 기다리지 않는다 */
	static final Duration BUSY_WAIT = Duration.ofSeconds(10);
	interface Pause { void sleep(Duration d) throws InterruptedException; }
	Pause pause = d -> Thread.sleep(d.toMillis());

	public ChatLlmClient(RestClient.Builder builder, ModelConfig models, BrieflyProperties props, OpenRouterProperties openrouter,
			GeminiProperties gemini, LlmProperties llm) {
		this(builder, models, props, openrouter, gemini, llm, null);
	}

	@Autowired
	public ChatLlmClient(RestClient.Builder builder, ModelConfig models, BrieflyProperties props, OpenRouterProperties openrouter,
			GeminiProperties gemini, LlmProperties llm, UserAiKeys userKeys) {
		this.userKeys = userKeys;
		settings = new ChatProviderSettings(props.fal(), openrouter, gemini, llm);
		candidates = new ChatModelCandidates(settings.provider(), models, props.fal(), gemini, llm, Clock.systemUTC());
		transport = new ChatHttpTransport(builder, settings);
		userSettings = new ChatProviderSettings(props.fal(), openrouter, gemini, userModels);
		userTransport = new ChatHttpTransport(builder, userSettings);
		// 서비스의 Gemini 전용 모델 이름을 사용자 OpenRouter 경로에 섞지 않는다 (모델 설정표의 단계별 배정)
		userCandidates = new ChatModelCandidates(ChatLlmClient.Provider.OPENROUTER, models, props.fal(), gemini, userModels, Clock.systemUTC());
		log.info("AI 호출: {} · {}", provider().label(), describe());
	}

	public static Provider choose(String setting, BrieflyProperties.Fal fal, OpenRouterProperties openrouter, GeminiProperties gemini) {
		return ChatProviderSettings.choose(setting, fal, openrouter, gemini);
	}

	public String describe() { return settings.describe(); }
	public Provider provider() { return settings.provider(); }
	public boolean configured() { return settings.configured(); }

	@Override
	public LlmResult complete(LlmCall call) {
		var own = viaUserKey(call);
		if (own.isPresent()) return own.get();
		settings.requireConfigured();
		return complete(call, settings, candidates, transport, settings.apiKey());
	}

	/**
	 * 지금 호출자가 자기 OpenRouter 키를 연결했으면 그 키로 부른 결과.
	 * 연결이 없거나 실패하면 빈 값 (부른 쪽이 서비스 기본 AI로 이어 간다)
	 */
	Optional<LlmResult> viaUserKey(LlmCall call) {
		var user = AiCaller.current().orElse(null);
		var key = user == null || userKeys == null ? Optional.<UserAiKeys.Key>empty() : userKeys.openRouter(user);
		if (key.isEmpty()) return Optional.empty();
		var selected = key.get();
		// 서비스의 Gemini 전용 모델 이름을 사용자 OpenRouter 경로에 섞지 않는다.
		try {
			var result = complete(call, userSettings, userCandidates, userTransport, selected.value());
			userKeys.used(user, selected);
			return Optional.of(result);
		} catch (LlmException e) {
			// 사용자 키 문제는 "확인 필요"로 알리고, 어떤 실패든 광고는 서비스 기본 AI로 이어서 만든다
			if (e.userKeyRejected()) userKeys.needsAttention(user, selected);
			log.warn("사용자 OpenRouter 호출 실패 stage={} ({}), 서비스 기본 AI로", call.stage(), e.kind());
			return Optional.empty();
		}
	}

	private LlmResult complete(LlmCall call, ChatProviderSettings route, ChatModelCandidates choices, ChatHttpTransport http, String apiKey) {
		try {
			return round(call, route, choices, http, apiKey);
		} catch (LlmException e) {
			if (e.kind() != LlmException.Kind.UNAVAILABLE) throw e;
			log.warn("{} stage={} 모든 모델이 붐빔, {}초 쉬고 한 번 더", route.provider().label(), call.stage(), BUSY_WAIT.toSeconds());
			try {
				pause.sleep(BUSY_WAIT);
			} catch (InterruptedException ie) {
				Thread.currentThread().interrupt();
				throw e;
			}
			return round(call, route, choices, http, apiKey);
		}
	}

	/** 후보를 차례로 한 번씩 부른다 */
	private LlmResult round(LlmCall call, ChatProviderSettings route, ChatModelCandidates choices, ChatHttpTransport http, String apiKey) {
		LlmException last = null;
		for (String model : choices.candidates(call.stage())) {
			try {
				return http.once(call, model, apiKey);
			} catch (LlmException e) {
				last = e;
				choices.failed(model, e.kind());
				boolean tryNext = e.kind() == LlmException.Kind.UNAVAILABLE || e.kind() == LlmException.Kind.RATE_LIMIT
						|| e.kind() == LlmException.Kind.BAD_RESPONSE;
				if (!tryNext) throw e;
				log.warn("{} stage={} model={} 실패({}), 예비 모델로", route.provider().label(), call.stage(), model, e.getMessage());
			}
		}
		throw last;
	}
}
