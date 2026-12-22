package app.adcheck.support;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.json.JsonMapper;

import app.adcheck.platform.ai.LlmCall;

/**
 * 블로그 글·상세페이지(page 모듈)용 가짜 AI. 지시문에 든 사실 목록을 읽어 규격에 맞는 글을 기계적으로 만든다.
 * 숫자는 사실에 적힌 것만 쓰고 사실 번호를 붙이므로 사실 잠금·규칙 검수를 통과한다. 문장 품질은 보지 않는다.
 */
final class DemoPageAi {

	private static final String MARK = "# 페이지 작업: ";
	private static final Pattern FACT = Pattern.compile("^- ([A-Za-z0-9_]+): (.+?) \\((?:근거: (.+)|근거 없음)\\)$", Pattern.MULTILINE);
	private static final Pattern FIX = Pattern.compile("^- \\[(\\d+),(\\d+)\\] ", Pattern.MULTILINE);
	private static final Pattern PRODUCT = Pattern.compile("^제품명: (.+)$", Pattern.MULTILINE);

	private record Fact(String code, String content, String evidence) {
	}

	private DemoPageAi() {
	}

	static boolean handles(LlmCall call) {
		return call.user() != null && call.user().startsWith(MARK);
	}

	static String answer(String prompt, JsonMapper mapper) {
		String task = prompt.substring(MARK.length(), prompt.indexOf('\n')).strip();
		Object out = switch (task) {
			case "WRITE_BLOG" -> blog(prompt);
			case "WRITE_DETAIL" -> detail(prompt);
			case "REPAIR" -> repair(prompt);
			default -> Map.of("findings", List.of());
		};
		return mapper.writeValueAsString(out);
	}

	private static Map<String, Object> blog(String prompt) {
		List<Fact> facts = facts(prompt);
		String product = product(prompt);
		var sections = new ArrayList<Map<String, Object>>();
		sections.add(section("INTRO", "", List.of(block("TEXT", "매일 쓰는 물건은 작은 차이가 오래 남아요. " + product + "를 소개해요.", List.of()))));
		for (Fact fact : facts.stream().limit(4).toList()) {
			sections.add(section("BODY", fact.content(), List.of(block("TEXT", about(fact), List.of(fact.code())))));
		}
		sections.add(section("CLOSING", "", List.of(block("TEXT", "궁금한 점은 판매 페이지에서 확인해 보세요.", List.of()))));
		var scenes = List.of("morning sunlight", "sunlit forest", "quiet beach", "misty mountains", "ocean waves", "summer sky");
		for (int i = 0; i < sections.size(); i++) sections.get(i).put("sceneQuery", scenes.get(i));
		return written(product + " 이야기", facts, sections);
	}

	private static Map<String, Object> detail(String prompt) {
		List<Fact> facts = facts(prompt);
		String product = product(prompt);
		var sections = new ArrayList<Map<String, Object>>();
		sections.add(section("HERO", "", List.of(block("TEXT", "하루를 조금 더 편하게 만드는 " + product, List.of()))));
		String category = category(prompt);
		for (Fact fact : facts.stream().filter(f -> !category.equals("식품")
				|| !f.content().matches("^(원재료|영양정보|영양성분).*")).limit(3).toList()) {
			sections.add(section("FEATURE", fact.content(), List.of(block("TEXT", about(fact), List.of(fact.code())))));
		}
		// 업종 구성에 맞는 구역을 하나 더한다 (주장 없는 문장이라 사실 잠금을 통과한다)
		if (category.equals("의류")) {
			sections.add(section("FIT", "핏과 소재", List.of(block("TEXT", "편하게 입기 좋은 핏이에요.", List.of()))));
			sections.add(section("CARE", "이렇게 관리해요", List.of(block("BULLET", "뒤집어서 단독 세탁해요", List.of()),
					block("BULLET", "그늘에서 말려요", List.of()))));
		} else if (category.equals("식품")) {
			sections.add(section("HOWTO", "먹는 법·보관", List.of(block("BULLET", "포장에 적힌 방법을 확인해 주세요.", List.of()))));
		} else {
			if (category.equals("화장품"))
				sections.add(section("INGREDIENTS", "핵심 성분", List.of(block("BULLET", "피부에 닿는 느낌을 생각한 성분을 담았어요", List.of()))));
			sections.add(section("HOWTO", "이렇게 써 보세요", List.of(block("BULLET", "처음 쓰기 전에 가볍게 헹궈요", List.of()),
					block("BULLET", "쓰고 난 뒤에는 잘 말려서 보관해요", List.of()))));
		}
		return written(product, facts, sections);
	}

	/** "## 업종" 다음 줄 (의류·화장품·식품·일반). 없으면 일반 */
	private static String category(String prompt) {
		int at = prompt.indexOf("## 업종\n");
		if (at < 0) return "일반";
		int from = at + "## 업종\n".length();
		int end = prompt.indexOf('\n', from);
		return prompt.substring(from, end < 0 ? prompt.length() : end).strip();
	}

	/** 걸린 블록을 주장 없는 무난한 문장으로 바꾼다 */
	private static Map<String, Object> repair(String prompt) {
		var blocks = new ArrayList<Map<String, Object>>();
		Matcher m = FIX.matcher(prompt.substring(prompt.indexOf("## 고칠 블록")));
		while (m.find()) {
			var fix = new LinkedHashMap<String, Object>();
			fix.put("sectionIndex", Integer.parseInt(m.group(1)));
			fix.put("blockIndex", Integer.parseInt(m.group(2)));
			fix.put("text", "자세한 내용은 판매 페이지에서 확인해 보세요.");
			fix.put("factIds", List.of());
			blocks.add(fix);
		}
		return Map.of("blocks", blocks);
	}

	private static String about(Fact fact) {
		return fact.content() + (fact.evidence() == null ? "이라 믿고 쓸 수 있어요." : ". " + fact.evidence() + "로 확인했어요.");
	}

	private static Map<String, Object> written(String title, List<Fact> facts, List<Map<String, Object>> sections) {
		var out = new LinkedHashMap<String, Object>();
		out.put("plan", Map.of("target", "제품을 처음 보는 사람", "message", title, "factIds", facts.stream().map(Fact::code).toList()));
		out.put("title", title);
		out.put("sections", sections);
		return out;
	}

	private static Map<String, Object> section(String kind, String heading, List<Map<String, Object>> blocks) {
		var out = new LinkedHashMap<String, Object>();
		out.put("kind", kind);
		out.put("heading", heading);
		out.put("blocks", blocks);
		return out;
	}

	private static Map<String, Object> block(String type, String text, List<String> factIds) {
		var out = new LinkedHashMap<String, Object>();
		out.put("type", type);
		out.put("text", text);
		out.put("factIds", factIds);
		return out;
	}

	private static List<Fact> facts(String prompt) {
		var out = new ArrayList<Fact>();
		int from = prompt.indexOf("## 사실 목록");
		int to = prompt.indexOf("\n## ", from + 1);
		Matcher m = FACT.matcher(prompt.substring(Math.max(from, 0), to < 0 ? prompt.length() : to));
		while (m.find()) out.add(new Fact(m.group(1), m.group(2), m.group(3)));
		return out;
	}

	private static String product(String prompt) {
		Matcher m = PRODUCT.matcher(prompt);
		return m.find() ? m.group(1).strip() : "이 제품";
	}
}
