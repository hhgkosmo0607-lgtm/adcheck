package app.briefly.page.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 받은 글 검수: 체험단·외주가 써 온 글을 문장으로 나눠 글 검수 규칙(PageRules)을 그대로 댄다.
 * 받은 글에는 근거 번호가 없으므로 숫자·최상급은 그 제품의 확정 사실 전체와 제품 정보에 대조한다.
 */
public final class TextReview {

	/** 한 번에 검수하는 글의 길이 한도 */
	public static final int MAX_CHARS = 20_000;

	/**
	 * 검수에서 찾은 한 곳.
	 *
	 * @param sentence 걸린 문장. 글 전체에 대한 것이면 null
	 * @param found    틀린 낱말. 문장에서 그대로 찾을 수 있다. 없을 수 있다
	 * @param suggest  바꿀 값. 답이 하나일 때만 있다
	 */
	public record Line(Rule rule, Severity severity, String sentence, String found, String suggest, String message) {
	}

	/** FAIL이 하나도 없어야 통과 */
	public record Result(List<Line> findings) {
		public Result {
			findings = findings == null ? List.of() : List.copyOf(findings);
		}

		public boolean passed() {
			return findings.stream().noneMatch(l -> l.severity().blocks());
		}
	}

	private final PageRules rules;
	private final Lexicon words;

	public TextReview(PageLanguage language) {
		this.rules = new PageRules(language);
		this.words = language.words();
	}

	/** 줄바꿈과 문장 끝(. ! ?)에서 나눈다. "1.2L"처럼 뒤에 빈칸이 없는 점에서는 나누지 않는다 */
	public static List<String> sentences(String text) {
		var out = new ArrayList<String>();
		if (text == null) return out;
		for (String piece : text.split("\\R+|(?<=[.!?。！？])\\s+")) {
			if (!piece.isBlank()) out.add(piece.strip());
		}
		return out;
	}

	/** 문장마다 블록 하나인 글로 바꾼다. 제목은 제품 이름으로 채워 빈 제목 규칙에 걸리지 않게 한다 */
	public static PageDraft draft(String productName, String text) {
		return new PageDraft(productName, List.of(new Section(SectionKind.BODY, null, null, sentences(text).stream().map(Block::text).toList())));
	}

	/**
	 * 규칙 검수. 문장에 대한 지적만 남기고, 협찬 글이면 광고 표시 문구가 있는지 본다.
	 *
	 * @param draft     draft()로 만든 글
	 * @param sponsored 협찬·광고 글인지 (대가를 받고 쓴 글은 광고 표시가 있어야 한다)
	 */
	public List<Finding> check(PageDraft draft, boolean sponsored, Grounds grounds, List<String> forbidden, TermFinder medical) {
		var out = new ArrayList<>(rules.check(draft, grounds, forbidden, medical).findings().stream().filter(Finding::onBlock).toList());
		if (sponsored && words.disclosures(draft.text()).isEmpty())
			out.add(Finding.fail(Rule.DISCLOSURE, Finding.NONE, Finding.NONE, null, null,
					"광고 표시 문구가 없습니다. 협찬·제공받은 글이면 \"협찬\", \"제공받아\", \"#광고\" 같은 표시를 넣어야 합니다"));
		return out;
	}

	/** 지적마다 걸린 문장을 붙여 결과로 만든다 */
	public static Result result(PageDraft draft, List<Finding> findings) {
		return new Result(findings.stream().map(f -> new Line(f.rule(), f.severity(),
				draft.block(f.sectionIndex(), f.blockIndex()).map(Block::text).orElse(null), f.found(), f.suggest(), f.message())).toList());
	}
}
