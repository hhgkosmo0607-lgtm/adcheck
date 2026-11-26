package app.briefly.page.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 규칙 검수. 같은 글과 사실이면 늘 같은 결과가 나온다.
 * 제목은 구역 순번 -1, 구역 제목은 블록 순번 -1로 적는다.
 */
public final class PageRules {

	private final NumberReader numbers;
	private final Lexicon words;

	public PageRules(PageLanguage language) {
		this.numbers = language.numbers();
		this.words = language.words();
	}

	/**
	 * @param forbidden 브랜드 금지 표현
	 * @param medical   질병·치료 표현 찾기
	 */
	public PageReport check(PageDraft draft, Grounds grounds, List<String> forbidden, TermFinder medical) {
		var out = new ArrayList<Finding>();
		var banned = forbidden == null ? List.<String>of() : forbidden;
		if (draft.title().isEmpty()) out.add(Finding.fail(Rule.EMPTY, Finding.NONE, Finding.NONE, null, null, "제목이 없습니다"));
		else text(out, Finding.NONE, Finding.NONE, draft.title(), grounds.facts(), grounds, banned, medical);
		if (draft.sections().isEmpty()) out.add(Finding.fail(Rule.EMPTY, Finding.NONE, Finding.NONE, null, null, "남은 내용이 없습니다. 다시 만들어주세요"));
		for (int s = 0; s < draft.sections().size(); s++) {
			Section section = draft.sections().get(s);
			// 코드가 제품 정보로 채운 구역은 숫자·최상급·근거 번호를 보지 않는다
			boolean byCode = section.kind().filledByCode();
			if (section.blocks().isEmpty())
				out.add(Finding.fail(Rule.EMPTY, s, Finding.NONE, null, null, section.kind().label() + " 구역에 내용이 없습니다"));
			if (section.heading() != null) text(out, s, Finding.NONE, section.heading(), byCode ? null : grounds.facts(), grounds, banned, medical);
			for (int b = 0; b < section.blocks().size(); b++) {
				Block block = section.blocks().get(b);
				if (!byCode) unknownFacts(out, s, b, block, grounds);
				List<Fact> cited = grounds.cited(block.factIds());
				text(out, s, b, block.text(), byCode ? null : cited.isEmpty() ? grounds.facts() : cited, grounds, banned, medical);
			}
		}
		return new PageReport(out);
	}

	/**
	 * AI 의미 검수의 지적을 글의 자리와 잇는다. 글에 실제로 있는 문장을 인용한 지적만 남긴다.
	 *
	 * @param sentence AI가 인용한 문장
	 */
	public static Optional<Finding> meaning(PageDraft draft, String sentence, String problem) {
		if (sentence == null || problem == null || problem.isBlank()) return Optional.empty();
		String quote = squash(sentence);
		if (quote.length() < 4) return Optional.empty();
		for (int s = 0; s < draft.sections().size(); s++) {
			var blocks = draft.sections().get(s).blocks();
			for (int b = 0; b < blocks.size(); b++) {
				if (squash(blocks.get(b).text()).contains(quote))
					return Optional.of(Finding.check(Rule.MEANING, s, b, sentence.strip(), problem.strip()));
			}
		}
		return Optional.empty();
	}

	/** AI 의미 검수를 하지 못했다는 표시. 숨기지 않고 사람이 한 번 더 보게 한다 */
	public static Finding reviewSkipped() {
		return Finding.check(Rule.MEANING, Finding.NONE, Finding.NONE, null, "AI 의미 검수를 하지 못했습니다. 뜻이 사실과 같은지 직접 확인해주세요");
	}

	private void unknownFacts(List<Finding> out, int s, int b, Block block, Grounds grounds) {
		for (String id : block.factIds()) {
			if (grounds.fact(id).isEmpty())
				out.add(Finding.fail(Rule.UNKNOWN_FACT, s, b, id, null, "사실 목록에 없는 번호입니다: " + id));
		}
	}

	/**
	 * 글 한 덩이를 본다.
	 *
	 * @param basis 숫자·최상급을 대조할 사실. 블록은 근거 번호의 사실, 제목처럼 번호가 없는 글은 사실 목록 전체.
	 *              null이면 숫자·최상급은 보지 않는다
	 */
	private void text(List<Finding> out, int s, int b, String text, List<Fact> basis, Grounds grounds, List<String> banned,
			TermFinder medical) {
		if (basis != null) {
			numbers(out, s, b, text, basis, grounds);
			for (String word : words.superlatives(text)) {
				if (!grounds.productSays(word) && basis.stream().noneMatch(f -> f.content().contains(word)))
					out.add(Finding.fail(Rule.SUPERLATIVE, s, b, word, null, "근거 없는 최상급·비교 표현입니다: " + word));
			}
		}
		for (String memo : words.leftovers(text))
			out.add(Finding.fail(Rule.LEFTOVER, s, b, memo, null, "작업 메모가 남아 있습니다: " + memo));
		for (String term : medical.find(text))
			out.add(Finding.fail(Rule.MEDICAL, s, b, term, null, "질병·치료 표현은 쓸 수 없습니다: " + term));
		for (String term : banned) {
			if (term != null && !term.isBlank() && squash(text).contains(squash(term)))
				out.add(Finding.fail(Rule.FORBIDDEN, s, b, term.strip(), null, "브랜드에서 쓰지 않기로 한 표현입니다: " + term.strip()));
		}
	}

	private void numbers(List<Finding> out, int s, int b, String text, List<Fact> cited, Grounds grounds) {
		Set<String> allowed = numbers.values(cited.stream().map(Fact::text).toList());
		Set<String> product = numbers.values(grounds.productTexts());
		for (var reading : numbers.checked(text)) {
			if (allowed.contains(reading.key()) || product.contains(reading.key())) continue;
			String right = stated(cited, reading.unit());
			out.add(Finding.fail(Rule.NUMBER, s, b, reading.text(), right,
					right == null ? "근거 사실에 없는 숫자입니다: " + reading.text()
							: "근거 사실과 다른 숫자입니다: " + reading.text() + " (사실: " + right + ")"));
		}
	}

	/** 근거 사실이 이 단위의 값을 하나만 말하면 그 표기. 여러 개거나 없으면 null */
	private String stated(List<Fact> cited, String unit) {
		var texts = new LinkedHashMap<String, String>();
		for (Fact fact : cited) {
			for (var reading : numbers.checked(fact.text())) {
				if (reading.unit().equals(unit)) texts.putIfAbsent(reading.key(), reading.text());
			}
		}
		return texts.size() == 1 ? texts.values().iterator().next() : null;
	}

	/** 띄어쓰기와 대소문자를 무시하고 비교한다 */
	static String squash(String text) {
		return text.replaceAll("[\\s\\u00a0]+", "").toLowerCase(Locale.ROOT);
	}
}
