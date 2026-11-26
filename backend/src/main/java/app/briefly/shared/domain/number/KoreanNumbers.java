package app.briefly.shared.domain.number;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 한국어 숫자 표기 읽기: "2백만 원", "3만 5천 원", "1억 2천만 원", "30%", "2천 개", "1,200ml".
 * 정규식 다섯 개(두 덩이 금액·금액·퍼센트·규격 수치·개수)를 차례로 대고, 앞에서 읽은 자리는 다시 읽지 않는다.
 */
public final class KoreanNumbers implements NumberReader {

	/** 이보다 작은 개수는 글에 흔해서("3단계", "2명이") 사실과 대조하지 않는다 */
	static final int MIN_CHECKED_COUNT = 10;

	private static final Map<String, Long> SCALE = Map.of("십", 10L, "백", 100L, "천", 1_000L, "만", 10_000L, "억", 100_000_000L);
	private static final String NOT_A_PRICE = "(?![단래료])"; // 원단·원래·원료

	private static final Pattern MONEY_TWO_PART = Pattern.compile(
			"(\\d[\\d,]*)\\s*(억|만)\\s*(\\d[\\d,]*)\\s*(천|백|십)?(만|천|백)?\\s*원" + NOT_A_PRICE);
	private static final Pattern MONEY = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(천|백|십)?(억|만|천|백)?\\s*원" + NOT_A_PRICE);
	private static final Pattern PERCENT = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:%|퍼센트)");

	/** 규격 단위 → (기본 단위, 곱할 값). 1.2L과 1,200ml를 같은 값으로 본다 */
	private record Measure(String unit, String factor) {
	}

	private static final Map<String, Measure> MEASURES = Map.ofEntries(
			Map.entry("ml", new Measure("ml", "1")), Map.entry("㎖", new Measure("ml", "1")), Map.entry("밀리리터", new Measure("ml", "1")),
			Map.entry("l", new Measure("ml", "1000")), Map.entry("ℓ", new Measure("ml", "1000")), Map.entry("리터", new Measure("ml", "1000")),
			Map.entry("mg", new Measure("mg", "1")), Map.entry("g", new Measure("g", "1")), Map.entry("그램", new Measure("g", "1")),
			Map.entry("kg", new Measure("g", "1000")), Map.entry("㎏", new Measure("g", "1000")), Map.entry("킬로그램", new Measure("g", "1000")),
			Map.entry("mm", new Measure("mm", "1")), Map.entry("㎜", new Measure("mm", "1")), Map.entry("밀리미터", new Measure("mm", "1")),
			Map.entry("cm", new Measure("mm", "10")), Map.entry("㎝", new Measure("mm", "10")), Map.entry("센티미터", new Measure("mm", "10")),
			Map.entry("m", new Measure("mm", "1000")), Map.entry("미터", new Measure("mm", "1000")),
			Map.entry("인치", new Measure("인치", "1")), Map.entry("mah", new Measure("mAh", "1")), Map.entry("w", new Measure("W", "1")),
			Map.entry("kcal", new Measure("kcal", "1")), Map.entry("칼로리", new Measure("kcal", "1")),
			Map.entry("℃", new Measure("℃", "1")), Map.entry("시간", new Measure("시간", "1")));
	private static final Pattern MEASURE = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(" + longestFirst(MEASURES.keySet()) + ")(?![A-Za-z])",
			Pattern.CASE_INSENSITIVE);

	private static final Map<String, String> COUNT_ALIASES = Map.of("개입", "개", "곳", "개", "군데", "개");
	private static final List<String> COUNT_UNITS = List.of("개월", "개입", "군데", "가지", "박스", "세트", "켤레", "캡슐", "개", "명", "건", "회",
			"석", "곳", "종", "매", "병", "포", "장", "팩", "벌", "분");
	private static final Pattern COUNT = Pattern.compile("(\\d[\\d,]*)\\s*(천|백|만)?\\s*(?:여\\s*)?(" + String.join("|", COUNT_UNITS) + ")");

	@Override
	public List<Reading> read(String text) {
		if (text == null || text.isBlank()) return List.of();
		var found = new ArrayList<Reading>();
		var taken = new ArrayList<int[]>();
		for (Matcher m = MONEY_TWO_PART.matcher(text); m.find();) {
			BigDecimal upper = number(m.group(1)).multiply(scale(m.group(2)));
			BigDecimal lower = number(m.group(3)).multiply(scale(m.group(4))).multiply(scale(m.group(5)));
			take(found, taken, m, upper.add(lower), "원", true);
		}
		for (Matcher m = MONEY.matcher(text); m.find();) {
			if (free(taken, m)) take(found, taken, m, number(m.group(1)).multiply(scale(m.group(2))).multiply(scale(m.group(3))), "원", true);
		}
		for (Matcher m = PERCENT.matcher(text); m.find();) {
			take(found, taken, m, number(m.group(1)), "%", true);
		}
		for (Matcher m = MEASURE.matcher(text); m.find();) {
			if (!free(taken, m)) continue;
			Measure measure = MEASURES.get(m.group(2).toLowerCase(Locale.ROOT));
			take(found, taken, m, number(m.group(1)).multiply(new BigDecimal(measure.factor())), measure.unit(), true);
		}
		for (Matcher m = COUNT.matcher(text); m.find();) {
			if (!free(taken, m)) continue;
			BigDecimal amount = number(m.group(1)).multiply(scale(m.group(2)));
			String unit = COUNT_ALIASES.getOrDefault(m.group(3), m.group(3));
			take(found, taken, m, amount, unit, amount.compareTo(BigDecimal.valueOf(MIN_CHECKED_COUNT)) >= 0);
		}
		found.sort(Comparator.comparingInt(Reading::start));
		return List.copyOf(found);
	}

	private static void take(List<Reading> found, List<int[]> taken, Matcher m, BigDecimal amount, String unit, boolean checked) {
		found.add(new Reading(amount, unit, m.group(), m.start(), checked));
		taken.add(new int[] { m.start(), m.end() });
	}

	/** 앞선 정규식이 이미 읽은 자리에서 시작하지 않는지 */
	private static boolean free(List<int[]> taken, Matcher m) {
		return taken.stream().noneMatch(span -> span[0] <= m.start() && m.start() < span[1]);
	}

	private static BigDecimal number(String raw) {
		return new BigDecimal(raw.replace(",", ""));
	}

	private static BigDecimal scale(String word) {
		return word == null ? BigDecimal.ONE : BigDecimal.valueOf(SCALE.get(word));
	}

	/** 긴 단위를 먼저 대야 "ml"을 "m"으로 잘못 읽지 않는다 */
	private static String longestFirst(Iterable<String> units) {
		var sorted = new ArrayList<String>();
		units.forEach(sorted::add);
		sorted.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
		return String.join("|", sorted.stream().map(Pattern::quote).toList());
	}
}
