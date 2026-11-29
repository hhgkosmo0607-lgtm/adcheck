package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Pattern;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.context.CreativeMaterials;

/** 캡션의 되풀이·상투 마무리·권유 횟수만 검사한다. 필수 원문과 해시태그는 제외한다. */
final class CaptionQuality {

	private CaptionQuality() {}

	private static final int REPEATED_PHRASE = 3;
	private static final int MIN_NOUN_LENGTH = 1;
	private static final int REPEATED_INVITATION = 3;
	private static final Pattern MEASURE = Pattern.compile("\\d[\\d.,]*\\s*(?:가지|시간|분|초|개월|년|월|일|주|개|장|명|원|회|배|도|호|번|세|%|cm|mm|ml|kg|g|L|인치|㎝|㎜|㎖|ℓ)(?![A-Za-z])", Pattern.CASE_INSENSITIVE);
	private static final Pattern LIST_PREFIX = Pattern.compile("^\\s*(?:[✔✓✅☑]\\uFE0F?|[-*•]|\\d+[.)])\\s*");
	private static final Pattern CLICHE_ENDING = Pattern.compile("이\\s*글을\\s*공유|저장해\\s*두|친구에게\\s*(?:공유|보내)");
	private static final Pattern INVITATION_ENDING = Pattern.compile("(?:봐요?|보세요|하세요|세요)(?=[.!?…~]|\\s*(?:$|\\R))", Pattern.MULTILINE);
	private static final String PARAGRAPH_BREAK = "\\R\\s*\\R";
	private static final String WORD_SEPARATOR = "[^가-힣A-Za-z0-9%]+";
	private static final String PARTICLE = "(?:으로|에서|에는|의|을|를|이|가|은|는|에|와|과|로)$";
	private static final Pattern HASHTAG = Pattern.compile("(?<!\\S)#[^\\s#]+");

	static List<Problem> check(String caption, Brief brief) {
		if (caption == null || caption.isBlank()) return List.of();
		String text = caption;
		var required = new ArrayList<>(CreativeMaterials.requiredCaption(brief.look().creativeChoice()));
		if (brief.look().extras() != null) brief.look().extras().materials().forEach(m -> required.addAll(m.requiredText()));
		for (String original : required) if (!original.isBlank()) text = text.replace(original, "");
		text = HASHTAG.matcher(text).replaceAll("");
		var out = new ArrayList<Problem>();
		if (repeatedPhrase(text) || repeatedParagraph(text) || repeatedList(text)) {
			out.add(Problem.format(0, "caption", CopyRule.CAPTION_REPEAT,
					"같은 명사구·숫자와 단위를 세 번 쓰거나 첫 단락을 되풀이하지 마세요. 위 문장과 겹치는 목록은 빼고 필수 표시는 그대로 두세요"));
		}
		if (CLICHE_ENDING.matcher(text).find() || INVITATION_ENDING.matcher(text).results().count() >= REPEATED_INVITATION) {
			out.add(Problem.format(0, "caption", CopyRule.AI_STYLE,
					"공유·저장·친구에게 보내라는 마무리는 빼고 권유는 캡션 전체에서 한 번만 쓰세요. 필수 표시·해시태그는 보존하세요"));
		}
		return out;
	}

	private static boolean repeatedPhrase(String text) {
		var counts = new HashMap<String, Integer>();
		for (var match : MEASURE.matcher(text).results().toList()) {
			if (counts.merge(match.group().replaceAll("\\s+", ""), 1, Integer::sum) >= REPEATED_PHRASE) return true;
		}
		counts.clear();
		for (String line : text.lines().toList()) {
			var words = line.split(WORD_SEPARATOR);
			for (int i = 0; i + 1 < words.length; i++) {
				String first = words[i].replaceFirst(PARTICLE, ""), second = words[i + 1].replaceFirst(PARTICLE, "");
				if (!CopyQuality.nounPhrase(first, second, MIN_NOUN_LENGTH)) continue;
				if (counts.merge(first + " " + second, 1, Integer::sum) >= REPEATED_PHRASE) return true;
			}
		}
		return false;
	}

	private static boolean repeatedParagraph(String text) {
		var paragraphs = Pattern.compile(PARAGRAPH_BREAK).splitAsStream(text.strip()).filter(p -> !p.isBlank()).toList();
		return paragraphs.size() >= 2 && CopyQuality.repeats(paragraphs.get(0), paragraphs.get(1));
	}

	private static boolean repeatedList(String text) {
		var earlier = new StringBuilder();
		for (String line : text.lines().toList()) {
			var prefix = LIST_PREFIX.matcher(line);
			if (prefix.find()) {
				String item = line.substring(prefix.end()).strip().replaceAll("[.!?]+$", "");
				if (!item.isBlank() && earlier.toString().contains(item)) return true;
			} else earlier.append(line).append('\n');
		}
		return false;
	}
}
