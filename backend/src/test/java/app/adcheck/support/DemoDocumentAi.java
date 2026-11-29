package app.adcheck.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.platform.ai.LlmCall;

/**
 * 문서에서 사실 뽑기(catalog의 DocumentFactExtractor)용 가짜 AI. 쪽마다 숫자가 든 문장을 문서에 적힌 그대로 인용해 후보로 낸다.
 * 문장과 인용이 같은 글이라 인용·숫자 검증을 통과한다. 검증이 버리는 것도 보이게 문서에 없는 후보를 하나 섞는다.
 * 브랜드 문서(SORT)는 줄의 "제품 | 값" 앞부분을 제품 이름으로, 그런 구분이 없으면 이미 있는 제품 이름이 줄에 들어 있을 때 그 이름을,
 * 둘 다 아니면 빈 이름(브랜드 전체의 말)을 붙인다.
 */
final class DemoDocumentAi {

	private static final String MARK = "# 문서 작업: FACTS";
	private static final String SORT_MARK = "# 문서 작업: SORT";
	private static final String TRANSCRIBE_MARK = "# 문서 작업: TRANSCRIBE";
	/** 이미지 읽기(TRANSCRIBE)의 가짜 답: 그림을 보지 않고 늘 같은 글을 낸다 */
	static final String TRANSCRIBED = "이미지에서 읽은 라벨\n제품 무게는 250g입니다.\n소재 | 면 100%";
	private static final String KNOWN_TITLE = "## 이미 있는 제품\n";
	private static final String PAGES_TITLE = "## 쪽 목록 (JSON)\n";
	private static final int PER_PAGE = 3;
	private static final int MAX = 15;

	private DemoDocumentAi() {
	}

	static boolean handles(LlmCall call) {
		return call.user() != null && (call.user().startsWith(MARK) || call.user().startsWith(SORT_MARK) || call.user().startsWith(TRANSCRIBE_MARK));
	}

	static String answer(String prompt, JsonMapper mapper) {
		if (prompt.startsWith(SORT_MARK)) return sort(prompt, mapper);
		if (prompt.startsWith(TRANSCRIBE_MARK)) return mapper.writeValueAsString(Map.of("text", TRANSCRIBED));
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

	private static String sort(String prompt, JsonMapper mapper) {
		int from = prompt.indexOf(KNOWN_TITLE) + KNOWN_TITLE.length();
		var known = prompt.substring(from, prompt.indexOf("\n\n", from)).lines()
				.filter(l -> l.startsWith("- ")).map(l -> l.substring(2).strip()).toList();
		var facts = new ArrayList<Map<String, Object>>();
		JsonNode pages = mapper.readTree(prompt.substring(prompt.indexOf(PAGES_TITLE) + PAGES_TITLE.length()));
		for (JsonNode page : pages) {
			String locator = page.path("locator").asString();
			for (String sentence : page.path("text").asString().split("\\R+")) {
				String line = sentence.strip();
				if (line.length() < 6 || !line.matches(".*\\d.*") || facts.size() >= 40) continue;
				String product = line.contains("|") ? line.substring(0, line.indexOf('|')).strip()
						: known.stream().filter(line::contains).findFirst().orElse("");
				var one = fact(line, line, locator);
				one.put("product", product);
				facts.add(one);
			}
		}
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
