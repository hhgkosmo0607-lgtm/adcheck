package app.adcheck.platform.ai;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.json.JsonMapper;

/** AI 응답에서 JSON 객체만 꺼낸다 (```json 울타리, 앞뒤 설명 제거). */
public final class LlmJson {

	private LlmJson() {
	}

	public static String extract(String text) {
		String s = text.strip();
		int start = s.indexOf('{');
		int end = s.lastIndexOf('}');
		if (start < 0 || end < start) throw new LlmException(LlmException.Kind.BAD_RESPONSE, "JSON 객체가 없습니다");
		return s.substring(start, end + 1);
	}

	/**
	 * res의 답을 읽는다. 읽지 못하면 그 예외에 res의 사용량 줄(앞선 실패한 시도 + 이번 답)을 실어 던진다:
	 * 답을 받은 호출도 요금이 나갔으므로 실패 기록에 남아야 한다. completeRecorded로 받은 답에 쓴다.
	 * 사용량을 따로 모으는 호출부(AiUsages.call)는 이미 줄을 모았으므로 문자열 parse를 쓴다 (두 번 남지 않게).
	 */
	public static <T> T parse(JsonMapper mapper, LlmResult res, Class<T> type) {
		try {
			return parse(mapper, res.text(), type);
		} catch (LlmException e) {
			throw e.withUsages(res.usages());
		}
	}

	public static <T> T parse(JsonMapper mapper, String text, Class<T> type) {
		// AI가 JSON을 쓰다가 "Wait, ..." 같은 혼잣말 뒤에 고친 JSON을 한 번 더 쓰는 경우가 있다: 마지막 완결된 객체가 최종 답
		List<String> objects = objects(text);
		if (objects.size() > 1) {
			for (int i = objects.size() - 1; i >= 0; i--) {
				try {
					return mapper.readValue(objects.get(i), type);
				} catch (RuntimeException ignored) {
					// 앞 후보
				}
			}
		}
		String json = extract(text);
		try {
			return mapper.readValue(json, type);
		} catch (RuntimeException e) {
			// 가벼운 모델은 긴 HTML·CSS 문자열 안에 줄바꿈을 그대로 넣기도 한다: 그것만 너그럽게 한 번 더 읽는다
			try {
				return mapper.rebuild().enable(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS).build().readValue(json, type);
			} catch (RuntimeException ignored) {
				throw new LlmException(LlmException.Kind.BAD_RESPONSE, "JSON 형식 오류: " + firstLine(e.getMessage()));
			}
		}
	}

	/**
	 * 글 안의 완결된 JSON 객체들 (앞에서부터, 겹치지 않게). '{'마다 그 자리에서 괄호 짝을 맞춰 보고,
	 * 짝이 맞으면 후보로 넣고 그 뒤부터 이어 찾는다. 설명 문장 속 따옴표·괄호는 후보가 안 되거나 건너뛴다.
	 */
	static List<String> objects(String text) {
		List<String> out = new ArrayList<>();
		int i = text.indexOf('{');
		while (i >= 0) {
			int end = closing(text, i);
			if (end > 0) {
				out.add(text.substring(i, end + 1));
				i = text.indexOf('{', end + 1);
			} else {
				i = text.indexOf('{', i + 1);
			}
		}
		return out;
	}

	/** start의 '{'와 짝이 맞는 '}' 위치. JSON 문자열 안의 괄호는 세지 않는다. 짝이 없으면 -1 */
	private static int closing(String text, int start) {
		int depth = 0;
		boolean inString = false;
		boolean escaped = false;
		for (int i = start; i < text.length(); i++) {
			char c = text.charAt(i);
			if (inString) {
				if (escaped) escaped = false;
				else if (c == '\\') escaped = true;
				else if (c == '"') inString = false;
			} else if (c == '"') {
				inString = true;
			} else if (c == '{') {
				depth++;
			} else if (c == '}' && --depth == 0) {
				return i;
			}
		}
		return -1;
	}

	private static String firstLine(String s) {
		if (s == null) return "";
		int nl = s.indexOf('\n');
		return nl < 0 ? s : s.substring(0, nl);
	}
}
