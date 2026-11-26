package app.briefly.shared.domain.ai;

import java.math.BigDecimal;

/**
 * 호출별 사용량. 출력 토큰에는 생각 토큰이 포함된다.
 * provider는 실제로 부른 제공자 이름(ANTHROPIC·OPENAI·GPU·GEMINI 등), cacheReadTokens는 입력 가운데 캐시에서 읽은 토큰 수다.
 * 둘 다 모르면 null (예전 기록·가짜 AI).
 */
public record LlmUsage(Stage stage, String model, int promptTokens, int completionTokens, Integer reasoningTokens,
		BigDecimal costUsd, long durationMs, String provider, Integer cacheReadTokens) {
	public LlmUsage { reasoningTokens = reasoningTokens == null ? 0 : reasoningTokens; }

	public LlmUsage(Stage stage, String model, int promptTokens, int completionTokens, Integer reasoningTokens,
			BigDecimal costUsd, long durationMs) {
		this(stage, model, promptTokens, completionTokens, reasoningTokens, costUsd, durationMs, null, null);
	}

	/** 예전 호출 코드와 저장 JSON은 생각 토큰을 0으로 읽는다. */
	public LlmUsage(Stage stage, String model, int promptTokens, int completionTokens, BigDecimal costUsd, long durationMs) {
		this(stage, model, promptTokens, completionTokens, 0, costUsd, durationMs);
	}

	/** 같은 호출을 다른 기록 단계로 적을 때 (제공자·캐시 토큰은 그대로) */
	public LlmUsage withStage(Stage other) {
		return new LlmUsage(other, model, promptTokens, completionTokens, reasoningTokens, costUsd, durationMs, provider, cacheReadTokens);
	}
}
