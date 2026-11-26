package app.briefly.platform.ai;

import java.time.Duration;

import app.briefly.platform.config.BrieflyProperties;
import app.briefly.platform.config.GeminiProperties;
import app.briefly.platform.config.LlmProperties;
import app.briefly.platform.config.OpenRouterProperties;

/** 공급자 선택과 연결·모델 설정. 키를 출력하는 문자열 표현은 만들지 않는다. */
final class ChatProviderSettings {
	private final ChatLlmClient.Provider provider;
	private final BrieflyProperties.Fal fal;
	private final OpenRouterProperties openrouter;
	private final GeminiProperties gemini;
	private final LlmProperties llm;

	ChatProviderSettings(BrieflyProperties.Fal fal, OpenRouterProperties openrouter, GeminiProperties gemini, LlmProperties llm) {
		this.fal = fal;
		this.openrouter = openrouter;
		this.gemini = gemini;
		this.llm = llm;
		this.provider = choose(llm.provider(), fal, openrouter, gemini);
	}

	ChatLlmClient.Provider provider() { return provider; }
	Duration timeout() {
		return switch (provider) {
			case GEMINI -> gemini.timeout();
			case OPENROUTER -> openrouter.timeout();
			default -> fal.timeout();
		};
	}

	void requireConfigured() {
		if (!has(apiKey())) {
			throw new LlmException(LlmException.Kind.AUTH, provider.label() + " 키가 설정되지 않았습니다 (" + switch (provider) {
				case GEMINI -> "GEMINI_API_KEY";
				case OPENROUTER -> "OPENROUTER_API_KEY";
				default -> "FAL_KEY";
			} + ")");
		}
	}

	boolean configured() { return has(apiKey()); }
	public static ChatLlmClient.Provider choose(String setting, BrieflyProperties.Fal fal, OpenRouterProperties openrouter, GeminiProperties gemini) {
		String s = setting == null ? "auto" : setting.strip().toLowerCase();
		if (s.equals("gemini")) return ChatLlmClient.Provider.GEMINI;
		if (s.equals("fal")) return ChatLlmClient.Provider.FAL;
		if (s.equals("openrouter")) return ChatLlmClient.Provider.OPENROUTER;
		if (has(fal.apiKey())) return ChatLlmClient.Provider.FAL;
		if (has(openrouter.apiKey())) return ChatLlmClient.Provider.OPENROUTER;
		if (has(gemini.apiKey())) return ChatLlmClient.Provider.GEMINI;
		return ChatLlmClient.Provider.FAL;
	}

	/** 지금 어떤 모델로 부르는지 (시작 로그용) */
	public String describe() {
		String all = llm.allStages();
		String fb = llm.fallback() != null ? llm.fallback() : provider == ChatLlmClient.Provider.GEMINI ? gemini.fallbackModel() : null;
		String stages = llm.models().isEmpty() ? "" : " · 단계별 " + llm.models();
		if (all != null) return "모든 단계 " + all + (fb != null ? " (예비 " + fb + ")" : "") + stages;
		if (provider == ChatLlmClient.Provider.GEMINI) return llm.allStages() == null && llm.fallback() == null
				? gemini.model() + " (예비 " + fb + "), 짧은 단계(요청 해석·사진 종류·상세 후보·후기 찾기)는 " + fb + " 먼저" + stages
				: "모든 단계 " + gemini.model() + " (예비 " + fb + ")" + stages;
		return "모델 설정표(model_config)" + (fb != null ? " · 예비 " + fb : "") + stages;
	}

	String apiKey() {
		return switch (provider) {
			case GEMINI -> gemini.apiKey();
			case OPENROUTER -> openrouter.apiKey();
			default -> fal.apiKey();
		};
	}

	String baseUrl() {
		return switch (provider) {
			case GEMINI -> gemini.baseUrl();
			case OPENROUTER -> openrouter.baseUrl();
			default -> fal.baseUrl();
		};
	}

	private static boolean has(String s) {
		return s != null && !s.isBlank();
	}
}
