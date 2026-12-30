package app.adcheck.catalog.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import app.adcheck.shared.domain.number.NumberReader;
import app.adcheck.shared.domain.number.NumberReader.Reading;

/** 한 제품의 사실끼리 비교한다. 목록과 확정·교체가 같은 판정을 쓴다. */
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

	/** 제품 상세에는 사실을 다시 복사하지 않고 두 행의 ID와 원문 값만 싣는다. */
	public record ValueConflict(UUID factId, UUID currentId, String value, String currentValue, String unit) {
	}

	public record FactReview(List<ValueConflict> conflicts, List<UUID> matchesConfirmed, List<UUID> matchesPending) {
		public FactReview {
			conflicts = List.copyOf(conflicts);
			matchesConfirmed = List.copyOf(matchesConfirmed);
			matchesPending = List.copyOf(matchesPending);
		}
	}

	private record Parsed(BrandFact fact, FactMeaning meaning, Set<String> timeSubject) {
		private Parsed {
			timeSubject = Set.copyOf(timeSubject);
		}
	}

	private final NumberReader numbers;
	private final Pattern productPrefix;

	public FactClashes(NumberReader numbers) {
		this(numbers, null);
	}

	public FactClashes(NumberReader numbers, String productName) {
		this.numbers = numbers;
		var labels = new ArrayList<String>();
		if (productName != null && !productName.isBlank()) {
			var words = List.of(productName.strip().split("\\s+"));
			labels.add(String.join("\\s*", words.stream().map(Pattern::quote).toList()));
			// 이름에 든 규격(예: 500ml)은 단독으로 나오면 사실의 값일 수 있다.
			for (String word : words) {
				if (words.size() > 1 && word.matches("\\p{L}[\\p{L}\\p{N}]*")) labels.add(Pattern.quote(word));
			}
		}
		labels.add("(?:이\\s*)?(?:제품|상품)");
		productPrefix = Pattern.compile("^(?:" + String.join("|", labels) + ")(?:에는|의|은|는|이|가|에)?[\\s:：|,]+",
				Pattern.CASE_INSENSITIVE);
	}

	private Parsed parse(BrandFact fact) {
		String content = productPrefix.matcher(fact.content().strip()).replaceFirst("");
		var meaning = FactMeaning.read(content, numbers.read(content));
		boolean hours = meaning.value() != null && meaning.value().unit().equals("시간");
		return new Parsed(fact, meaning, hours ? subject(content) : Set.of());
	}

	/** 같은 값은 안내만 한다. 이전 값은 중복·충돌 어느 쪽에도 끼지 않는다. */
	public FactReview review(List<BrandFact> facts) {
		var active = facts.stream().filter(f -> !f.retired()).map(this::parse).toList();
		var confirmed = active.stream().filter(p -> p.fact().confirmed()).toList();
		var known = new LinkedHashSet<FactMeaning.DuplicateKey>();
		var counts = new HashMap<FactMeaning.DuplicateKey, Integer>();
		for (Parsed p : active) {
			var key = p.meaning().duplicateKey();
			if (p.fact().confirmed()) known.add(key);
			else counts.merge(key, 1, Integer::sum);
		}
		var matchesConfirmed = new ArrayList<UUID>();
		var matchesPending = new ArrayList<UUID>();
		var conflicts = new ArrayList<ValueConflict>();
		for (Parsed p : active) {
			UUID id = p.fact().id();
			if (p.fact().pending()) {
				var key = p.meaning().duplicateKey();
				if (known.contains(key)) matchesConfirmed.add(id);
				if (counts.get(key) > 1) matchesPending.add(id);
			}
			for (Clash clash : compare(p, confirmed)) {
				UUID current = clash.current().id();
				if (p.fact().confirmed() && id.compareTo(current) > 0) continue;
				conflicts.add(new ValueConflict(id, current, clash.pendingValue(), clash.currentValue(), clash.unit()));
			}
		}
		return new FactReview(conflicts, matchesConfirmed, matchesPending);
	}

	public List<Clash> among(List<BrandFact> facts) {
		var confirmed = facts.stream().filter(BrandFact::confirmed).map(this::parse).toList();
		return facts.stream().filter(BrandFact::pending).map(this::parse).flatMap(p -> compare(p, confirmed).stream()).toList();
	}

	public List<Clash> of(BrandFact candidate, List<BrandFact> facts) {
		return compare(parse(candidate), facts.stream().filter(BrandFact::confirmed).map(this::parse).toList());
	}

	private List<Clash> compare(Parsed candidate, List<Parsed> confirmed) {
		var mine = candidate.meaning();
		Reading value = mine.value();
		if (value == null || !value.checked()) return List.of();
		boolean hours = value.unit().equals("시간");
		if (mine.attribute() == null && !hours) return List.of();
		var out = new ArrayList<Clash>();
		for (Parsed old : confirmed) {
			if (candidate.fact().id().equals(old.fact().id())) continue;
			Reading other = old.meaning().value();
			if (other == null || !value.unit().equals(other.unit())) continue;
			if (hours) {
				// 보온·보냉 시간은 기존의 낱말 비교와 이미 알려진 시간 처리 방식을 유지한다.
				if (!sameSubject(candidate.timeSubject(), old.timeSubject())) continue;
				if (candidate.fact().pending() && value.key().equals(other.key())) return List.of();
			} else if (!mine.attribute().equals(old.meaning().attribute())) continue;
			if (!value.key().equals(other.key())) {
				out.add(new Clash(candidate.fact(), old.fact(), value.unit(), value.text(), other.text()));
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
