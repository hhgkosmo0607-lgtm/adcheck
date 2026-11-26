package app.briefly.platform.ai;

import org.springframework.web.client.RestClient;

import app.briefly.platform.config.GpuProperties;
import app.briefly.platform.config.OpenAiProperties;

/** OpenAI와 자체 GPU 서버: 기존 chat/completions 전송(ChatHttpTransport)을 그대로 쓴다. */
final class ChatRoutedProvider implements RoutedProvider {
	private final ChatHttpTransport transport;
	private final String apiKey;
	private final String model;
	private final boolean images;
	private final String missing;

	private ChatRoutedProvider(ChatHttpTransport transport, String apiKey, String model, boolean images, String missing) {
		this.transport = transport;
		this.apiKey = apiKey;
		this.model = has(model) ? model.strip() : null;
		this.images = images;
		this.missing = missing;
	}

	/** 스키마가 있으면 구조화 출력(json_schema), 없으면 JSON 모드 */
	static ChatRoutedProvider openAi(RestClient.Builder builder, OpenAiProperties props, ModelPrices prices) {
		String missing = !has(props.apiKey()) ? "OPENAI_API_KEY" : !has(props.model()) ? "OPENAI_MODEL" : !has(props.baseUrl()) ? "OPENAI_BASE_URL" : null;
		var wire = new ChatRequestBody.Wire(true, true, props.sendTemperature());
		return new ChatRoutedProvider(missing == null
				? new ChatHttpTransport(builder, ChatLlmClient.Provider.OPENAI, props.baseUrl(), props.timeout(), wire, prices) : null,
				props.apiKey(), props.model(), props.images(), missing);
	}

	/** 스키마 구조화 출력은 쓰지 않는다. JSON 모드는 설정에 따르고, 끄면 글로 받는다 */
	static ChatRoutedProvider gpu(RestClient.Builder builder, GpuProperties props, ModelPrices prices) {
		String missing = !has(props.baseUrl()) ? "GPU_LLM_BASE_URL" : !has(props.model()) ? "GPU_LLM_MODEL" : null;
		var wire = new ChatRequestBody.Wire(props.jsonMode(), false, props.sendTemperature());
		return new ChatRoutedProvider(missing == null
				? new ChatHttpTransport(builder, ChatLlmClient.Provider.GPU, props.baseUrl(), props.timeout(), wire, prices) : null,
				props.apiKey(), props.model(), props.images(), missing);
	}

	@Override
	public boolean configured() { return missing == null; }

	@Override
	public String missing() { return missing; }

	@Override
	public String defaultModel() { return model; }

	@Override
	public boolean images() { return images; }

	@Override
	public LlmResult complete(LlmCall call, String model) {
		return transport.once(call, model, apiKey);
	}

	private static boolean has(String s) {
		return s != null && !s.isBlank();
	}
}
