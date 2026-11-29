package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import app.adcheck.ad.domain.CopyResult;

/** 실제 광고에서 되풀이된 AI 말버릇과 사양을 그대로 옮긴 말투. 제작 실패 사유가 아닌 경고로 쓴다. */
public final class StyleRules {

	private StyleRules() {
	}

	private static final Pattern CLICHE = Pattern.compile(
			"만나 ?보세요|특별한\\s*경험|혁신적인|놓치지\\s*마세요|선사(?:합니다|하는)|매력적인|차원이\\s*다른|인생템|역대급|고민\\s*끝");
	private static final Pattern INVITATION = Pattern.compile("(해|어|아|여) ?보세요");
	/** 숫자와 단위 ("14cm", "350 ml") */
	private static final String MEASURE = "\\d[\\d.,]*\\s*(?:cm|mm|ml|mL|kg|g|L|인치|㎝|㎜|㎖|ℓ)(?![A-Za-z])";
	/** 사양 이름 바로 뒤에 숫자를 붙인 자료 말투 ("공식 높이 14cm", "용량: 350ml") */
	private static final Pattern SPEC = Pattern.compile(
			"(?:(?:공식|정격|규격|제품)\\s*)?(?:높이|너비|가로|세로|폭|지름|직경|용량|무게|중량|크기|사이즈|길이|두께)\\s*[:：]?\\s*" + MEASURE);
	private static final Pattern MEASURES = Pattern.compile(MEASURE);
	/** 한 칸에 숫자·단위가 이만큼 늘어서면 사양 나열로 본다 */
	private static final int LISTED_MEASURES = 3;
	private static final String FORMAL_ENDING = "니다";
	private static final String PUNCTUATION = "\\p{P}";
	private static final String WORD_SEPARATOR = "\\s+";

	public static List<Problem> check(CopyResult copy) {
		var out = new ArrayList<Problem>();
		int invitations = 0;
		String previous = "";
		int repeated = 0;
		for (var card : copy.cards()) {
			for (var slot : card.slots()) {
				invitations = checkText(out, card.index(), slot.name(), slot.text(), invitations);
				checkSpecs(out, card.index(), slot.name(), slot.text());
			}
			String body = card.text("body");
			String ending = ending(body);
			repeated = !ending.isEmpty() && ending.equals(previous) ? repeated + 1 : 1;
			if (repeated >= 3 && !ending.endsWith(FORMAL_ENDING)) {
				out.add(issue(card.index(), "body", ending,
						"이어지는 카드 본문이 '" + ending + "'(으)로 끝납니다. 끝맺음을 다르게 써 주세요"));
			}
			previous = ending;
		}
		checkText(out, 0, "caption", copy.caption(), invitations);
		return out;
	}

	private static int checkText(List<Problem> out, int card, String slot, String text, int invitations) {
		if (text == null || text.isBlank()) return invitations;
		var cliches = CLICHE.matcher(text);
		while (cliches.find()) {
			String term = cliches.group();
			out.add(issue(card, slot, term,
					"'" + term + "'는 광고마다 나오는 말이라 AI가 쓴 티가 납니다. 이 제품만의 말로 바꿔 주세요"));
		}
		var asks = INVITATION.matcher(text);
		boolean warned = false;
		while (asks.find()) {
			if (++invitations > 3 && !warned) {
				out.add(issue(card, slot, asks.group(),
						"'~해 보세요' 같은 권유가 광고 전체에서 3번 넘게 나옵니다. 이 칸은 권유 대신 다른 말로 써 주세요"));
				warned = true;
			}
		}
		return invitations;
	}

	/** 카드 문장이 자료의 사양을 붙여 넣은 듯하면 경고한다. 캡션은 장점 목록을 쓰므로 보지 않는다 */
	private static void checkSpecs(List<Problem> out, int card, String slot, String text) {
		if (text == null || text.isBlank()) return;
		var spec = SPEC.matcher(text);
		if (spec.find()) {
			out.add(issue(card, slot, spec.group(),
					"'" + spec.group() + "'처럼 사양을 그대로 옮긴 말투입니다. 쓰는 사람에게 좋은 점으로 자연스럽게 풀어 써 주세요"));
			return;
		}
		if (MEASURES.matcher(text).results().count() >= LISTED_MEASURES) {
			out.add(issue(card, slot, text,
					"숫자·단위가 " + LISTED_MEASURES + "개 이상 늘어서 사양 목록처럼 읽힙니다. 꼭 필요한 숫자 하나만 문장 속에 쓰고 나머지는 좋은 점으로 풀어 써 주세요"));
		}
	}

	private static String ending(String text) {
		if (text == null) return "";
		String clean = text.replaceAll(PUNCTUATION, "").strip();
		if (clean.isEmpty()) return "";
		String[] words = clean.split(WORD_SEPARATOR);
		String word = words[words.length - 1];
		return word.substring(Math.max(0, word.length() - 3));
	}

	private static Problem issue(int card, String slot, String text, String reason) {
		// 기존 경고 규격을 쓴다. 경고 여부는 kind가 아닌 warnings 목록으로 구분한다.
		return new Problem(Problem.Kind.FORMAT, card, slot, text, CopyRule.AI_STYLE, reason, null);
	}
}
