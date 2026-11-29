package app.adcheck.platform.ai;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** OpenAI 호환 요청 본문과 이미지 내용을 만든다. */
final class ChatRequestBody {
	private ChatRequestBody() {}

	/**
	 * 제공자마다 다른 본문 옵션.
	 *
	 * @param jsonMode    JSON을 청하면 response_format(json_object)을 보낸다
	 * @param jsonSchema  호출에 스키마가 있으면 response_format(json_schema)으로 보낸다 (OpenAI 구조화 출력)
	 * @param temperature temperature를 보낸다
	 */
	record Wire(boolean jsonMode, boolean jsonSchema, boolean temperature) {
		/** fal.ai·OpenRouter·Gemini 경로: 스키마는 보내지 않는다 */
		static final Wire BASIC = new Wire(true, false, true);
	}

	static Map<String, Object> create(LlmCall call, String model, ChatLlmClient.Provider provider) {
		return create(call, model, provider, Wire.BASIC);
	}

	static Map<String, Object> create(LlmCall call, String model, ChatLlmClient.Provider provider, Wire wire) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", model);
		body.put("messages", List.of(
				Map.of("role", "system", "content", call.system()),
				Map.of("role", "user", "content", userContent(call))));
		if (wire.temperature()) body.put("temperature", call.temperature());
		if (wire.jsonSchema() && call.schema() != null) {
			body.put("response_format", Map.of("type", "json_schema", "json_schema",
					Map.of("name", call.schema().name(), "strict", true, "schema", call.schema().schema())));
		} else if (call.json() && wire.jsonMode()) {
			body.put("response_format", Map.of("type", "json_object"));
		}
		// OpenRouter는 이렇게 청하면 응답 usage에 실제 비용(cost)을 넣어 준다
		if (provider == ChatLlmClient.Provider.OPENROUTER) body.put("usage", Map.of("include", true));

		return body;
	}

	/** 이미지가 있으면 OpenAI 호환 형식의 [글, 이미지...] 배열로 보낸다. */
	private static Object userContent(LlmCall call) {
		if (call.images().isEmpty()) return call.user();
		List<Object> parts = new ArrayList<>();
		parts.add(Map.of("type", "text", "text", call.user()));
		for (LlmImage img : call.images()) {
			String url = "data:" + img.contentType() + ";base64," + Base64.getEncoder().encodeToString(img.bytes());
			parts.add(Map.of("type", "image_url", "image_url", Map.of("url", url)));
		}
		return parts;
	}
}
