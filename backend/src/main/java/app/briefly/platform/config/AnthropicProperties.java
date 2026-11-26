package app.briefly.platform.config;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Claude 직접 연결 (Anthropic 공식 Java SDK, Messages API). 단계별 경로(LLM_PROVIDER=routed)에서만 쓴다.
 *
 * @param apiKey          ANTHROPIC_API_KEY
 * @param baseUrl         비우면 SDK 기본 주소. GVC가 Anthropic 형식의 중계 주소를 주면 여기에 넣는다 (테스트는 가짜 서버 주소)
 * @param model           기본 모델. 경로표의 모델 칸이 비면 이 모델을 부른다. 날짜 접미사 없이 적는다
 * @param timeout         응답을 기다리는 시간
 * @param maxTokens       한 번에 받을 최대 출력 토큰 (스트리밍이 아닐 때)
 * @param streamMaxTokens 스트리밍으로 받을 때의 최대 출력 토큰
 * @param streamStages    출력이 길 수 있어 스트리밍으로 받는 단계 이름
 * @param maxRetries      SDK가 일시 장애에 스스로 다시 부르는 횟수
 * @param defaultEffort   단계별 값이 없을 때의 생각 깊이 (low·medium·high·xhigh·max, 비우면 보내지 않음)
 * @param effort          단계별 생각 깊이 (키는 단계 이름). 적지 않은 단계는 기본값: PLAN=medium, COPY=low
 */
@ConfigurationProperties("briefly.anthropic")
public record AnthropicProperties(
		String apiKey,
		String baseUrl,
		@DefaultValue("claude-opus-5-5") String model,
		@DefaultValue("300s") Duration timeout,
		@DefaultValue("16000") long maxTokens,
		@DefaultValue("32000") long streamMaxTokens,
		@DefaultValue({"COPY", "DESIGN"}) List<String> streamStages,
		@DefaultValue("1") int maxRetries,
		@DefaultValue("low") String defaultEffort,
		Map<String, String> effort) {

	public AnthropicProperties {
		// .env에 이름만 있고 값이 빈 줄(ANTHROPIC_MODEL=)이면 기본 모델을 쓴다
		model = model == null || model.isBlank() ? "claude-opus-5-5" : model.strip();
		streamStages = streamStages == null ? List.of() : List.copyOf(streamStages);
		var merged = new HashMap<String, String>(Map.of("PLAN", "medium", "COPY", "low"));
		if (effort != null) effort.forEach((stage, value) -> merged.put(stage.toUpperCase(), value));
		effort = Map.copyOf(merged);
	}

	/** 이 단계의 생각 깊이. 보내지 않을 때는 null */
	public String effortFor(String stage) {
		String value = effort.getOrDefault(stage.toUpperCase(), defaultEffort);
		return value == null || value.isBlank() ? null : value.strip().toLowerCase();
	}

	public boolean streams(String stage) {
		return streamStages.stream().anyMatch(s -> s.equalsIgnoreCase(stage));
	}

	@Override
	public String toString() {
		return "AnthropicProperties[비공개]";
	}
}
