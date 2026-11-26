package app.briefly.platform.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Google Gemini API (OpenAI 호환 엔드포인트). Google AI Studio에서 무료로 받은 키로 쓸 수 있다.
 * 무료 등급은 모든 단계를 한 모델로 돌린다 (검수를 다른 계열로 하는 원칙은 fal.ai 쪽에서 지킨다).
 * 기본 모델: 2026-10 무료 등급에서 gemini-3.8-flash는 붐빔(503)·한도(429)가 잦아 3.6-flash로 둔다.
 */
@ConfigurationProperties("briefly.gemini")
public record GeminiProperties(
		String apiKey,
		@DefaultValue("https://generativelanguage.googleapis.com/v1beta/openai") String baseUrl,
		@DefaultValue("gemini-3.6-flash") String model,
		@DefaultValue("gemini-3.5-flash-lite") String fallbackModel,
		@DefaultValue("120s") Duration timeout) {
}
