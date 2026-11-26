package app.briefly.catalog.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import app.briefly.shared.domain.number.NumberReader;
import app.briefly.shared.domain.number.NumberReader.Reading;

/**
 * 값이 다른 사실 찾기: 새 사실이 이미 확정된 사실과 같은 대상을 말하고 단위가 같은데 값이 다르면 짝으로 돌려준다.
 * 대상이 같은지는 숫자·꾸밈말·서술어를 뺀 낱말로 본다: 낱말이 적은 쪽의 낱말이 모두 다른 쪽에 있어야 한다 ("보온" ⊂ "텀블러 보온").
 * "본체 무게"와 "뚜껑 무게"는 서로 빠진 낱말이 있어 다른 대상이다.
 */
public final class FactClashes {

	/**
	 * @param unit         값이 다른 단위 (원, %, 시간, ml …)
	 * @param pendingValue 새 사실에 적힌 값 그대로 ("24시간")
	 * @param currentValue 지금 확정된 사실에 적힌 값 그대로 ("12시간")
	 */
	public record Clash(BrandFact pending, BrandFact current, String unit, String pendingValue, String currentValue) {
	}

	/** 대상을 가리지 못하는 꾸밈말. 낱말 비교에서 뺀다 */
	private static final Set<String> FILLERS = Set.of("최대", "최소", "이상", "이하", "기준", "제품", "유지", "지속", "가능", "포함", "제공",
			// 숫자를 지우고 남는 조사 ("320g으로" → "으로"). 대상이 아니라서 뺀다
			"으로", "으로는", "에서", "에는", "까지", "부터", "이라", "이라서", "이며", "이고", "정도", "가량");
	/** 서술어("유지됩니다", "가벼워요", "썼어요")도 대상이 아니라서 뺀다. 문장을 끝내는 말은 대부분 "요"·"다"로 끝난다 */
	private static final Pattern PREDICATE = Pattern.compile(".*[요다]$");
	private static final int MIN_WORD = 2;

	private final NumberReader numbers;

	public FactClashes(NumberReader numbers) {
		this.numbers = numbers;
	}

	/** 확정 대기 사실 전부의 짝 */
	public List<Clash> among(List<BrandFact> facts) {
		var out = new ArrayList<Clash>();
		for (BrandFact fact : facts) {
			if (fact.pending()) out.addAll(of(fact, facts));
		}
		return out;
	}

	/** 새 사실 하나와 값이 다른 확정 사실들 */
	public List<Clash> of(BrandFact candidate, List<BrandFact> facts) {
		List<Reading> mine = numbers.checked(candidate.content());
		if (mine.isEmpty()) return List.of();
		Set<String> subject = subject(candidate.content());
		var related = new ArrayList<BrandFact>();
		var known = new HashSet<String>();
		for (BrandFact old : facts) {
			if (!old.confirmed() || old.id().equals(candidate.id()) || !sameSubject(subject, subject(old.content()))) continue;
			List<Reading> theirs = numbers.checked(old.content());
			if (theirs.isEmpty()) continue;
			related.add(old);
			theirs.forEach(r -> known.add(r.key()));
		}
		var out = new ArrayList<Clash>();
		for (BrandFact old : related) {
			List<Reading> theirs = numbers.checked(old.content());
			for (Reading reading : mine) {
				// 같은 대상의 사실이 이미 가진 값은 다른 값이 아니다
				if (known.contains(reading.key())) continue;
				var same = theirs.stream().filter(r -> r.unit().equals(reading.unit())).findFirst();
				if (same.isEmpty()) continue;
				out.add(new Clash(candidate, old, reading.unit(), reading.text(), same.get().text()));
				break;
			}
		}
		return out;
	}

	/** 숫자와 꾸밈말을 뺀 낱말 */
	Set<String> subject(String content) {
		if (content == null) return Set.of();
		var text = new StringBuilder(content);
		for (Reading reading : numbers.read(content)) {
			for (int i = reading.start(); i < reading.start() + reading.text().length() && i < text.length(); i++) text.setCharAt(i, ' ');
		}
		var words = new LinkedHashSet<String>();
		for (String word : text.toString().toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) {
			if (word.length() >= MIN_WORD && !FILLERS.contains(word) && !PREDICATE.matcher(word).matches()) words.add(word);
		}
		return words;
	}

	/** 낱말이 적은 쪽의 낱말이 모두 다른 쪽에 있는지. 조사가 붙은 낱말("보온이")은 앞부분이 같으면 같은 낱말로 본다 */
	static boolean sameSubject(Set<String> a, Set<String> b) {
		if (a.isEmpty() || b.isEmpty()) return false;
		Set<String> small = a.size() <= b.size() ? a : b;
		Set<String> large = small == a ? b : a;
		return small.stream().allMatch(word -> large.stream().anyMatch(other -> other.startsWith(word) || word.startsWith(other)));
	}
}
