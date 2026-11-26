package app.briefly.support;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.json.JsonMapper;

import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.platform.ai.LlmCall;
import app.briefly.platform.ai.LlmClient;
import app.briefly.platform.ai.LlmResult;

/**
 * 키 없이 전체 흐름을 돌려보기 위한 가짜 AI.
 * 프롬프트에 들어간 사실 목록·카드 틀 규격을 읽어 규격에 맞는 카피를 기계적으로 만든다. 문장 품질은 보지 않는다.
 */
public class DemoLlmClient implements LlmClient {

	private static final Pattern FACT = Pattern.compile("^- ((?:p\\d+_)?fact_\\d+|topic_01): (.+?) \\((근거: (.+)|근거 없음.*)\\)$", Pattern.MULTILINE);
	private static final Pattern CARD = Pattern.compile("^\\d+\\. ([A-Z_]+)\\(.+?\\)( \\[일반 지식 가능\\])? — (.+)$", Pattern.MULTILINE);
	private static final Pattern SLOT = Pattern.compile("([a-z]+)(\\(선택\\))? 최대 (\\d+)자( \\[근거 필요\\])?");
	private static final Pattern KEY = Pattern.compile("핵심 메시지 \\(하나만 민다\\): (.+) \\[((?:p\\d+_)?fact_\\d+|topic_01)\\]");
	private static final Pattern BRAND = Pattern.compile("브랜드명: (.+)");
	private static final Pattern PRODUCT = Pattern.compile("제품명: (.+)");

	private final JsonMapper mapper = JsonMapper.builder().build();

	record Fact(String code, String content, String evidence) {
	}

	@Override
	public LlmResult complete(LlmCall call) {
		// 블로그 글·상세페이지(page 모듈)의 쓰기·고치기·검수 호출은 DemoPageAi가 답한다
		if (DemoPageAi.handles(call)) return new LlmResult(DemoPageAi.answer(call.user(), mapper),
				new LlmUsage(call.stage(), "demo/fake", 100, 100, BigDecimal.ZERO, 1));
		// 문서에서 사실 뽑기(catalog)는 DemoDocumentAi가 문서 글을 그대로 인용해 답한다
		if (DemoDocumentAi.handles(call)) return new LlmResult(DemoDocumentAi.answer(call.user(), mapper),
				new LlmUsage(call.stage(), "demo/fake", 100, 100, BigDecimal.ZERO, 1));
		String text = switch (call.stage()) {
			case BRIEF -> brief(call.user());
			case PLAN -> "{\"angle\":\"데모 기획\",\"cards\":[]}";
			case COPY -> copy(call.user());
			case REVIEW -> "{\"issues\":[]}";
			// 사진을 볼 수 없으므로 고르지 않는다 → 사진 종류 표시대로 넣는다
			case PHOTO -> "{}";
			// 사진을 볼 수 없으므로 답하지 않는다 → 기본 규칙으로 종류를 붙인다
			case PHOTO_KIND -> "";
			case FACTS, MATERIALS -> suggestFacts(call.user());
			case SPECS -> "{\"lines\":[]}";
			case REVIEWS -> "{\"quotes\":[]}";
			// 디자인은 짜지 않는다 → 기본 틀로 그린다
			case DESIGN -> "{}";
		};
		return new LlmResult(text, new LlmUsage(call.stage(), "demo/fake", 100, 100, BigDecimal.ZERO, 1));
	}

	/** 장점 찾기: 판매 페이지 글의 첫 줄을 그대로 인용하고, 사진이 있으면 사진 장점 하나 */
	private String suggestFacts(String prompt) {
		var out = new ArrayList<Map<String, Object>>();
		int at = prompt.indexOf("## 판매 페이지 글");
		if (at >= 0) {
			String first = prompt.substring(at).lines().skip(1).filter(l -> !l.isBlank()).findFirst().orElse("").strip();
			if (!first.startsWith("없음") && !first.startsWith("##")) {
				String quote = first.length() > 30 ? first.substring(0, 30) : first;
				out.add(Map.of("content", quote.length() > 20 ? quote.substring(0, 20) : quote, "source", "PAGE", "quote", quote));
			}
		}
		if (!prompt.contains("## 사진\n없음")) out.add(Map.of("content", "사진 속 단정한 디자인", "source", "PHOTO", "quote", ""));
		return mapper.writeValueAsString(Map.of("facts", out));
	}

	private String brief(String prompt) {
		List<Fact> facts = facts(prompt);
		String request = prompt.substring(prompt.indexOf("## 요청 문장") + 8);
		String key = facts.stream()
				.filter(f -> request.contains(f.content().split(" ")[0]))
				.map(Fact::code).findFirst().orElse(null);
		var out = new LinkedHashMap<String, Object>();
		out.put("goal", request.contains("정보") ? "INTEREST" : "PURCHASE");
		out.put("template", null);
		out.put("keyFactCode", key);
		out.put("notes", List.of());
		return mapper.writeValueAsString(out);
	}

	private String copy(String prompt) {
		List<Fact> facts = facts(prompt);
		List<Fact> evidenced = facts.stream().filter(f -> f.evidence() != null).toList();
		Matcher km = KEY.matcher(prompt);
		boolean hasKey = km.find();
		String keyMessage = hasKey ? km.group(1) : "오늘의 추천";
		String keyCode = hasKey ? km.group(2) : null;
		Fact keyFact = facts.stream().filter(f -> f.code().equals(keyCode)).findFirst().orElse(null);
		String brand = find(BRAND, prompt, "브랜드");
		String product = find(PRODUCT, prompt, brand);

		List<Fact> benefitOrder = new ArrayList<>();
		if (keyFact != null) benefitOrder.add(keyFact);
		evidenced.stream().filter(f -> f != keyFact).forEach(benefitOrder::add);

		// 사진만 구성: 카드 틀 규격 없이 캡션·해시태그만 쓴다 (표지 글은 서버가 카탈로그에서 채움)
		if (!prompt.contains("## 카드 틀 규격")) {
			var caption = new LinkedHashMap<String, Object>();
			caption.put("template", "PHOTO_ONLY");
			caption.put("cards", List.of());
			caption.put("caption", product + " 사진으로 만나 보세요");
			caption.put("hashtags", List.of("#" + brand.replace(" ", "")));
			return mapper.writeValueAsString(caption);
		}
		List<Map<String, Object>> cards = new ArrayList<>();
		Matcher cm = CARD.matcher(prompt.substring(prompt.indexOf("## 카드 틀 규격")));
		int index = 0, benefit = 0, knowledge = 0;
		while (cm.find()) {
			index++;
			String role = cm.group(1);
			List<Map<String, Object>> slots = new ArrayList<>();
			Matcher sm = SLOT.matcher(cm.group(3));
			while (sm.find()) {
				String name = sm.group(1);
				int max = Integer.parseInt(sm.group(3));
				boolean claim = sm.group(4) != null;
				String t;
				List<String> ids = List.of();
				boolean gk = false;
				switch (role) {
					case "COVER" -> {
						t = name.equals("title") ? keyMessage : product;
						if (keyCode != null) ids = List.of(keyCode);
					}
					case "PROBLEM" -> t = name.equals("title") ? "이런 고민 있으셨죠?" : "매일 쓰는 물건이 조금 더 나았으면 했다면";
					case "PRODUCT" -> t = name.equals("title") ? product : brand + "가 준비했어요";
					case "BENEFIT" -> {
						Matcher owner = Pattern.compile("^" + index + "번 카드:.*factIds는 (p\\d+_)", Pattern.MULTILINE).matcher(prompt);
						String prefix = owner.find() ? owner.group(1) : "";
						List<Fact> matching = benefitOrder.stream().filter(fact -> fact.code().startsWith(prefix)).toList();
						Fact f = matching.get(benefit % matching.size());
						t = name.equals("title") ? f.content() : f.evidence() + "로 확인했어요";
						if (claim) ids = List.of(f.code());
					}
					case "HOW_TO" -> t = name.equals("title") ? "이렇게 쓰세요" : "매일 가볍게 사용해 보세요";
					case "SPEC" -> t = "꼼꼼히 살펴보세요";
					case "KNOWLEDGE" -> {
						t = name.equals("title") ? "알아두면 좋은 점 " + (knowledge + 1) : "생활 속 작은 습관이 차이를 만들어요";
						gk = claim;
					}
					case "BRIDGE" -> {
						t = name.equals("title") ? "그래서 " + brand : keyMessage;
						if (claim) ids = List.of(keyCode);
					}
					case "CTA" -> t = prompt.contains("제품이 없으면") && !prompt.contains("번 카드:")
							? name.equals("title") ? "핵심을 기억해요" : "필요할 때 다시 볼 수 있게 저장해요"
							: name.equals("title") ? "구매 안내" : "프로필 링크에서 확인하세요";
					default -> t = "내용";
				}
				var slot = new LinkedHashMap<String, Object>();
				slot.put("name", name);
				slot.put("text", cut(t, max));
				slot.put("factIds", ids);
				slot.put("generalKnowledge", gk);
				slots.add(slot);
			}
			if (role.equals("BENEFIT")) benefit++;
			if (role.equals("KNOWLEDGE")) knowledge++;
			cards.add(Map.of("index", index, "role", role, "slots", slots));
		}
		var out = new LinkedHashMap<String, Object>();
		out.put("cards", cards);
		out.put("caption", keyMessage + "\n\n" + brand + " " + product + "\n\n구매는 프로필 링크에서!");
		out.put("hashtags", List.of("#" + brand.replace(" ", ""), "#데일리"));
		return mapper.writeValueAsString(out);
	}

	private static List<Fact> facts(String prompt) {
		List<Fact> out = new ArrayList<>();
		Matcher m = FACT.matcher(prompt);
		while (m.find()) {
			if (out.stream().noneMatch(f -> f.code().equals(m.group(1)))) {
				out.add(new Fact(m.group(1), m.group(2), m.group(4)));
			}
		}
		return out;
	}

	private static String find(Pattern p, String s, String def) {
		Matcher m = p.matcher(s);
		return m.find() ? m.group(1).strip() : def;
	}

	private static String cut(String s, int max) {
		return s.codePointCount(0, s.length()) <= max ? s : s.substring(0, s.offsetByCodePoints(0, max));
	}
}
