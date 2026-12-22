package app.adcheck.page.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import app.adcheck.shared.domain.number.NumberReader;
import app.adcheck.shared.domain.wording.FoodClaims;

/**
 * 규칙 검수. 같은 글과 사실이면 늘 같은 결과가 나온다.
 * 제목은 구역 순번 -1, 구역 제목은 블록 순번 -1로 적는다.
 */
public final class PageRules {

	/** 숫자 없는 이전 값은 이보다 짧으면 글과 대조하지 않는다 (짧은 낱말은 우연히 겹친다) */
	private static final int MIN_RETIRED_WORDS = 4;

	private final NumberReader numbers;
	private final Lexicon words;

	public PageRules(PageLanguage language) {
		this.numbers = language.numbers();
		this.words = language.words();
	}

	/** 검수 한 번에 쓰는 값: 제품 정보의 숫자와 지금 사실 전체의 숫자 (블록마다 다시 읽지 않게 한 번만 읽는다) */
	private record Known(Set<String> product, Set<String> current) {
		Known {
			product = Set.copyOf(product);
			current = Set.copyOf(current);
		}
	}

	/**
	 * @param forbidden 브랜드 금지 표현
	 * @param medical   질병·치료 표현 찾기
	 */
	public PageReport check(PageDraft draft, Grounds grounds, List<String> forbidden, TermFinder medical) {
		var out = new ArrayList<Finding>();
		var banned = forbidden == null ? List.<String>of() : forbidden;
		var known = new Known(numbers.values(grounds.productTexts()), numbers.values(grounds.facts().stream().map(Fact::text).toList()));
		if (draft.title().isEmpty()) out.add(Finding.fail(Rule.EMPTY, Finding.NONE, Finding.NONE, null, null, "제목이 없습니다"));
		else text(out, Finding.NONE, Finding.NONE, draft.title(), grounds.facts(), grounds, known, banned, medical);
		if (draft.sections().isEmpty()) out.add(Finding.fail(Rule.EMPTY, Finding.NONE, Finding.NONE, null, null, "남은 내용이 없습니다. 다시 만들어주세요"));
		for (int s = 0; s < draft.sections().size(); s++) {
			Section section = draft.sections().get(s);
			// 코드가 제품 정보로 채운 구역은 근거 번호가 없다. 사람이 고친 줄도 걸리도록 숫자·최상급은 사실 목록 전체와 대조한다
			boolean byCode = section.kind().filledByCode();
			if (section.blocks().isEmpty())
				out.add(Finding.fail(Rule.EMPTY, s, Finding.NONE, null, null, section.kind().label() + " 구역에 내용이 없습니다"));
			if (section.heading() != null) text(out, s, Finding.NONE, section.heading(), grounds.facts(), grounds, known, banned, medical);
			if (section.kind().copiesFacts() && grounds.product() != null) copiedText(out, s, section, grounds.product());
			for (int b = 0; b < section.blocks().size(); b++) {
				Block block = section.blocks().get(b);
				// 요청한 고지를 그대로 담은 안내 블록은 사용자가 넣으라고 한 글이라 숫자·낱말을 보지 않는다
				if (requestedNotice(block, grounds)) continue;
				if (!byCode) unknownFacts(out, s, b, block, grounds);
				List<Fact> cited = grounds.cited(block.factIds());
				text(out, s, b, block.text(), byCode || cited.isEmpty() ? grounds.facts() : cited, grounds, known, banned, medical);
			}
		}
		String whole = squash(draft.text());
		for (String notice : grounds.notices()) {
			if (!whole.contains(squash(notice)))
				out.add(Finding.fail(Rule.MISSING_NOTICE, Finding.NONE, Finding.NONE, null, null, "필수 고지가 글에 없습니다: " + notice));
		}
		return new PageReport(out);
	}

	private static boolean requestedNotice(Block block, Grounds grounds) {
		return block.type().notice() && grounds.notices().stream().anyMatch(n -> squash(n).equals(squash(block.text())));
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

	/** 코드로 옮긴 글이 지금 사실·상세 정보와 다르면 지금 값을 제안한다. */
	private static void copiedText(List<Finding> out, int s, Section section, PageAssembly.Product product) {
		String label = section.kind().label();
		var want = PageAssembly.copiedBlocks(section.kind(), product).stream().map(Block::text).toList();
		if (want.isEmpty()) {
			out.add(Finding.fail(Rule.RETIRED_VALUE, s, Finding.NONE, null, null,
					label + " 정보가 없어졌습니다. 원본을 다시 넣거나 이 구역을 지워주세요"));
			return;
		}
		var blocks = section.blocks();
		for (int b = 0; b < blocks.size(); b++) {
			String now = b < want.size() ? want.get(b) : null;
			String text = blocks.get(b).text().strip();
			if (now != null && squash(now).equals(squash(text))) continue;
			out.add(Finding.fail(Rule.RETIRED_VALUE, s, b, text, now, now == null ? "지금 " + label + "에 없는 줄입니다: " + text
					: label + " 구역이 지금 사실과 다릅니다 (지금 값: " + now + ")"));
		}
		for (int b = blocks.size(); b < want.size(); b++)
			out.add(Finding.fail(Rule.RETIRED_VALUE, s, Finding.NONE, null, null, label + "에서 빠진 줄이 있습니다: " + want.get(b)));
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
	 * @param basis 숫자·최상급을 대조할 사실. 블록은 근거 번호의 사실, 제목처럼 번호가 없는 글은 사실 목록 전체
	 */
	private void text(List<Finding> out, int s, int b, String text, List<Fact> basis, Grounds grounds, Known known, List<String> banned,
			TermFinder medical) {
		numbers(out, s, b, text, basis, grounds, known);
		retiredWords(out, s, b, text, grounds);
		for (String word : words.superlatives(text)) {
			if (!grounds.productSays(word) && basis.stream().noneMatch(f -> f.content().contains(word)))
				out.add(Finding.fail(Rule.SUPERLATIVE, s, b, word, null, "근거 없는 최상급·비교 표현입니다: " + word));
		}
		for (String memo : words.leftovers(text))
			out.add(Finding.fail(Rule.LEFTOVER, s, b, memo, null, "작업 메모가 남아 있습니다: " + memo));
		for (String term : medical.find(text))
			out.add(Finding.fail(Rule.MEDICAL, s, b, term, null, "질병·치료 표현은 쓸 수 없습니다: " + term));
		if (grounds.food()) {
			for (String term : FoodClaims.in(text))
				out.add(Finding.fail(Rule.MEDICAL, s, b, term, null, FoodClaims.message(term)));
		}
		for (String term : banned) {
			if (term != null && !term.isBlank() && squash(text).contains(squash(term)))
				out.add(Finding.fail(Rule.FORBIDDEN, s, b, term.strip(), null, "브랜드에서 쓰지 않기로 한 표현입니다: " + term.strip()));
		}
	}

	private void numbers(List<Finding> out, int s, int b, String text, List<Fact> cited, Grounds grounds, Known known) {
		Set<String> allowed = numbers.values(cited.stream().map(Fact::text).toList());
		for (var reading : numbers.checked(text)) {
			// 이전 값은 근거와 다른 숫자보다 먼저 본다: 지금 값을 바꿀 값으로 알려 줄 수 있다
			var old = retiredFor(reading, grounds, known);
			if (old.isPresent()) {
				String now = old.get().current() == null ? null : stated(List.of(new Fact(null, old.get().current(), null)), reading.unit());
				out.add(Finding.fail(Rule.RETIRED_VALUE, s, b, reading.text(), now, now == null ? "이전 값입니다: " + reading.text()
						: "이전 값입니다: " + reading.text() + " (지금 값: " + now + ")"));
				continue;
			}
			if (allowed.contains(reading.key()) || known.product().contains(reading.key())) continue;
			String right = stated(cited, reading.unit());
			out.add(Finding.fail(Rule.NUMBER, s, b, reading.text(), right,
					right == null ? "근거 사실에 없는 숫자입니다: " + reading.text()
							: "근거 사실과 다른 숫자입니다: " + reading.text() + " (사실: " + right + ")"));
		}
	}

	/** 이 숫자가 이전 값에만 있는 값이면 그 이전 값. 지금 사실이나 제품 정보에도 있는 값은 이전 값으로 보지 않는다 */
	private Optional<RetiredValue> retiredFor(NumberReader.Reading reading, Grounds grounds, Known known) {
		if (grounds.retired().isEmpty() || known.current().contains(reading.key()) || known.product().contains(reading.key())) return Optional.empty();
		return grounds.retired().stream()
				.filter(r -> numbers.checked(r.content()).stream().anyMatch(old -> old.key().equals(reading.key()))).findFirst();
	}

	/** 숫자가 없는 이전 값("소가죽 소재")은 그 문구가 글에 그대로 있을 때 걸린다 */
	private void retiredWords(List<Finding> out, int s, int b, String text, Grounds grounds) {
		String squashed = squash(text);
		for (RetiredValue old : grounds.retired()) {
			String content = squash(old.content());
			if (content.length() < MIN_RETIRED_WORDS || !numbers.checked(old.content()).isEmpty() || !squashed.contains(content)) continue;
			if (grounds.facts().stream().anyMatch(f -> squash(f.content()).contains(content))) continue;
			out.add(Finding.fail(Rule.RETIRED_VALUE, s, b, old.content().strip(), old.current(), old.current() == null
					? "이전 값입니다: " + old.content().strip() : "이전 값입니다: " + old.content().strip() + " (지금 값: " + old.current() + ")"));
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
