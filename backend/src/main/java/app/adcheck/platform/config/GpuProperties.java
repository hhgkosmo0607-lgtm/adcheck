package app.adcheck.platform.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * GVC 자체 GPU 서버의 Coding LLM (OpenAI 호환 주소). 단계별 경로(LLM_PROVIDER=routed)에서만 쓴다.
 * 모델 이름·이미지 지원·JSON 모드는 선정 뒤 확인해서 넣는다 (docs/ai-routing.md 7장).
 *
 * @param baseUrl         GPU_LLM_BASE_URL. 비어 있으면 "설정 안 됨"
 * @param apiKey          GPU_LLM_API_KEY. 키 없이 열려 있는 서버면 비워 둔다
 * @param model           GPU_LLM_MODEL. 비어 있으면 "설정 안 됨"
 * @param images          이미지 입력 지원. 확인 전이라 기본은 false (이미지가 있는 호출은 이 서버로 보내지 않는다)
 * @param jsonMode        response_format(JSON 모드) 지원. false면 글로 받고 호출한 쪽이 JSON을 꺼낸다
 * @param sendTemperature temperature를 보낼지
 */
@ConfigurationProperties("adcheck.gpu")
public record GpuProperties(
		String baseUrl,
		String apiKey,
		String model,
		@DefaultValue("180s") Duration timeout,
		Boolean images,
		Boolean jsonMode,
		@DefaultValue("true") boolean sendTemperature) {

	public GpuProperties {
		// .env에 이름만 있고 값이 빈 줄(GPU_LLM_IMAGES=)이면 꺼진 것으로 본다
		images = images != null && images;
		jsonMode = jsonMode != null && jsonMode;
	}

	@Override
	public String toString() {
		return "GpuProperties[비공개]";
	}
}
