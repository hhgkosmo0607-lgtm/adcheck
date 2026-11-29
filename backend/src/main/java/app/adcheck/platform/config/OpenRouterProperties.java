package app.adcheck.platform.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * OpenRouter 직접 연결 (OpenAI 호환). 키 하나로 Claude·Gemini·GPT 등 모든 회사 모델을 부를 수 있어 모델 비교 시험에 쓴다.
 * 모델 이름은 fal과 같다 (예: anthropic/claude-haiku-5.5). 사용자 OpenRouter 연결(PKCE)도 같은 형식이다.
 */
@ConfigurationProperties("adcheck.openrouter")
public record OpenRouterProperties(
		String apiKey,
		@DefaultValue("https://openrouter.ai/api/v1") String baseUrl,
		@DefaultValue("120s") Duration timeout,
        @DefaultValue("https://openrouter.ai/auth") String authUrl,
        @DefaultValue("adcheck://ai/account/ai") String appReturnUrl) {
    @ConstructorBinding
    public OpenRouterProperties { }

    public OpenRouterProperties(String apiKey, String baseUrl, Duration timeout) {
        this(apiKey, baseUrl, timeout, "https://openrouter.ai/auth", "adcheck://ai/account/ai");
    }

    @Override public String toString() { return "OpenRouterProperties[비공개]"; }
}
