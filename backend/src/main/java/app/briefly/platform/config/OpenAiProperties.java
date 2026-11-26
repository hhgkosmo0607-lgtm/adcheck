package app.briefly.platform.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * OpenAI 직접 연결 (chat/completions). 단계별 경로(LLM_PROVIDER=routed)에서만 쓴다.
 *
 * @param apiKey          OPENAI_API_KEY
 * @param baseUrl         GVC가 중계 주소를 주면 바꾼다
 * @param model           기본 모델. 아직 정해지지 않아 기본값이 없다. 비어 있으면 이 제공자는 "설정 안 됨"으로 건너뛴다
 * @param images          이미지 입력이 되는 모델인지
 * @param sendTemperature temperature를 보낼지. 값을 받지 않는 모델이면 false
 */
@ConfigurationProperties("briefly.openai")
public record OpenAiProperties(
		String apiKey,
		@DefaultValue("https://api.openai.com/v1") String baseUrl,
		String model,
		@DefaultValue("120s") Duration timeout,
		@DefaultValue("true") boolean images,
		@DefaultValue("true") boolean sendTemperature) {

	public OpenAiProperties {
		// .env에 이름만 있고 값이 빈 줄(OPENAI_BASE_URL=)이면 기본 주소를 쓴다
		baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://api.openai.com/v1" : baseUrl.strip();
	}

	@Override
	public String toString() {
		return "OpenAiProperties[비공개]";
	}
}
