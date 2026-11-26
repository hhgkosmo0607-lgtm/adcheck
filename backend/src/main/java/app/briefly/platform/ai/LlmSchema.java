package app.briefly.platform.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI가 지켜야 하는 답의 모양 (JSON 스키마). 호출에 붙이면 구조화 출력을 지원하는 제공자는 이 모양대로만 답한다.
 * 지원하지 않는 제공자는 무시하고 지금처럼 글로 받는다 (호출한 쪽이 LlmJson으로 꺼낸다).
 *
 * @param name   스키마 이름 (영문·숫자·밑줄). OpenAI가 요구한다
 * @param schema JSON 스키마. 맨 위는 object
 */
public record LlmSchema(String name, Map<String, Object> schema) {

	public LlmSchema {
		schema = schema == null ? Map.of() : Map.copyOf(schema);
	}

	/** 객체. 구조화 출력의 규칙대로 모든 칸이 필수이고, 적지 않은 칸은 허용하지 않는다 */
	public static Map<String, Object> object(Map<String, Object> properties) {
		var out = new LinkedHashMap<String, Object>();
		out.put("type", "object");
		out.put("properties", properties);
		out.put("required", List.copyOf(properties.keySet()));
		out.put("additionalProperties", false);
		return out;
	}

	public static Map<String, Object> array(Map<String, Object> items) {
		return Map.of("type", "array", "items", items);
	}

	public static Map<String, Object> string() {
		return Map.of("type", "string");
	}

	public static Map<String, Object> integer() {
		return Map.of("type", "integer");
	}

	/** 순서를 지키는 칸 목록 (이름, 모양, 이름, 모양 …) */
	public static Map<String, Object> fields(Object... pairs) {
		var out = new LinkedHashMap<String, Object>();
		for (int i = 0; i + 1 < pairs.length; i += 2) out.put((String) pairs[i], pairs[i + 1]);
		return out;
	}
}
