package app.briefly.ad.adapter.out.ai;

import java.util.List;

/** 지시문 구역과 빈 값의 표기를 맞춘다. */
final class PromptText {

	private PromptText() {
	}

	static void section(StringBuilder u, String title, String body) {
		u.append("## ").append(title).append('\n').append(body).append("\n\n");
	}

	static String orDefault(String v, String def) {
		return v != null && !v.isBlank() ? v : def != null && !def.isBlank() ? def : "지정 없음";
	}

	static String orNone(String v) {
		return v == null || v.isBlank() ? "없음" : v;
	}

	static String joinOrNone(List<String> list) {
		return list == null || list.isEmpty() ? "없음" : String.join(", ", list);
	}

}
