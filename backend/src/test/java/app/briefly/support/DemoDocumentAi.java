package app.briefly.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.platform.ai.LlmCall;

/**
 * 문서에서 사실 뽑기(catalog의 DocumentFactExtractor)용 가짜 AI. 쪽마다 숫자가 든 문장을 문서에 적힌 그대로 인용해 후보로 낸다.
 * 문장과 인용이 같은 글이라 인용·숫자 검증을 통과한다. 검증이 버리는 것도 보이게 문서에 없는 후보를 하나 섞는다.
 */
final class DemoDocumentAi {

	private static final String MARK = "# 문서 작업: FACTS";
	private static final String PAGES_TITLE = "## 쪽 목록 (JSON)\n";
	private static final int PER_PAGE = 3;
	private static final int MAX = 15;

	private DemoDocumentAi() {
	}

	static boolean handles(LlmCall call) {
		return call.user() != null && call.user().startsWith(MARK);
	}

	static String answer(String prompt, JsonMapper mapper) {
		var facts = new ArrayList<Map<String, Object>>();
		JsonNode pages = mapper.readTree(prompt.substring(prompt.indexOf(PAGES_TITLE) + PAGES_TITLE.length()));
		for (JsonNode page : pages) {
			String locator = page.path("locator").asString();
			int taken = 0;
			for (String sentence : page.path("text").asString().split("\\R+|(?<=[.!?])\\s+")) {
				String line = sentence.strip();
				// 숫자가 든 문장이 광고에 쓸 사실일 가능성이 높다
				if (line.length() < 6 || line.length() > 100 || !line.matches(".*\\d.*") || taken >= PER_PAGE || facts.size() >= MAX) continue;
				facts.add(fact(line, line, locator));
				taken++;
			}
		}
		// 문서에 없는 인용: 서버의 검증이 버려야 한다
		if (!facts.isEmpty()) facts.add(fact("세계 최초로 개발된 제품이다", "세계 최초로 개발되었습니다", facts.get(0).get("locator").toString()));
		return mapper.writeValueAsString(Map.of("facts", facts));
	}

	private static Map<String, Object> fact(String statement, String quote, String locator) {
		var out = new LinkedHashMap<String, Object>();
		out.put("statement", statement);
		out.put("quote", quote);
		out.put("locator", locator);
		return out;
	}
}
