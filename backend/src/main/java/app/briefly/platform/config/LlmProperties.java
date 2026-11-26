package app.briefly.platform.config;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * AI 모델 고르기. 모델을 바꿔 가며 시험할 때 여기(환경 변수)만 바꾸고 서버를 다시 띄운다.
 *
 * @param provider      어디로 부를지: fal | openrouter | gemini | auto (키가 있는 쪽: fal → openrouter → gemini)
 * @param model         모든 단계를 이 모델로 (예: anthropic/claude-haiku-5.5, Gemini는 gemini-3.8-flash).
 *                      비우면 fal·openrouter는 모델 설정표(model_config)의 단계별 배정, gemini는 briefly.gemini.model
 * @param fallbackModel 앞 모델이 일시적으로 실패하면 부를 예비 모델. 비우면 원래 배정의 예비 모델
 * @param models        특정 단계만 다른 모델로 (키는 단계 이름, 예: COPY → anthropic/claude-sonnet-5.5). model보다 앞선다
 */
@ConfigurationProperties("briefly.llm")
public record LlmProperties(
		@DefaultValue("auto") String provider,
		String model,
		String fallbackModel,
		Map<String, String> models) {

	public LlmProperties {
		models = models == null ? Map.of() : Map.copyOf(models);
	}

	/** 모든 단계에 쓸 모델. 정하지 않았으면 null */
	public String allStages() {
		return has(model) ? model.strip() : null;
	}

	/** 이 단계에 정해 둔 모델 (단계별 → 전체 순). 없으면 null */
	public String modelFor(String stage) {
		return models.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(stage)).map(Map.Entry::getValue)
				.filter(LlmProperties::has).map(String::strip).findFirst().orElse(allStages());
	}

	public String fallback() {
		return has(fallbackModel) ? fallbackModel.strip() : null;
	}

	private static boolean has(String s) {
		return s != null && !s.isBlank();
	}
}
