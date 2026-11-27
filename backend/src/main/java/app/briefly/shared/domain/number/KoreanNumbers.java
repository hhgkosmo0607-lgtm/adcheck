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
 * 정규식(두 덩이 금액·금액·퍼센트·규격 수치·기간과 배수·개수)을 차례로 대고, 앞에서 읽은 자리는 다시 읽지 않는다.
 * "10~20%"처럼 범위로 적은 값은 앞 숫자도 같은 단위로 읽는다.
 */
public final class KoreanNumbers implements NumberReader {

	/** 이보다 작은 개수는 글에 흔해서("3단계", "2명이") 사실과 대조하지 않는다 */
	static final int MIN_CHECKED_COUNT = 10;

	private static final Map<String, Long> SCALE = Map.of("십", 10L, "백", 100L, "천", 1_000L, "만", 10_000L, "억", 100_000_000L);
	private static final String NOT_A_PRICE = "(?![단래료])"; // 원단·원래·원료

	private static final Pattern MONEY_TWO_PART = Pattern.compile(
			"(\\d[\\d,]*)\\s*(억|만)\\s*(\\d[\\d,]*)\\s*(천|백|십)?(만|천|백)?\\s*원" + NOT_A_PRICE);
	private static final Pattern MONEY = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(천|백|십)?(억|만|천|백)?\\s*원" + NOT_A_PRICE);
	private static final Pattern PERCENT = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:%|％|퍼센트|프로(?!그램|젝트|모션|필|세스|덕트))");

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
			Map.entry("kw", new Measure("W", "1000")), Map.entry("v", new Measure("V", "1")), Map.entry("hz", new Measure("Hz", "1")),
			Map.entry("db", new Measure("dB", "1")), Map.entry("mb", new Measure("MB", "1")), Map.entry("gb", new Measure("GB", "1")),
			Map.entry("tb", new Measure("TB", "1")), Map.entry("ppm", new Measure("ppm", "1")),
			Map.entry("℃", new Measure("℃", "1")), Map.entry("°c", new Measure("℃", "1")), Map.entry("시간", new Measure("시간", "1")));
	private static final Pattern MEASURE = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(" + longestFirst(MEASURES.keySet()) + ")(?![A-Za-z])",
			Pattern.CASE_INSENSITIVE);

	/**
	 * 기간·배수·온도. 작은 숫자여도 늘 대조한다 ("보증 1년"을 "3년"으로 쓰면 안 된다).
	 * 달력의 해("2024년")와 날짜("12월 25일"), 관용 표현("1년 내내", "365일")은 읽지 않는다.
	 */
	private static final Pattern SPAN = Pattern.compile("(?<![\\d.,])(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:"
			+ "(개월)|(년)(?!도|생|대|식|산|차|\\s*내내)|(일)(?!자|시|반|상|부|본|회용|체)"
			+ "|(주)(?!년|문|소|의|방|머니|요|차장)|(배)(?!송|터리|경|치|합|달|출|열|색|수|관|급|차|포|너|낭|려|우|정|당|분)|(도)(?!어|시|매|착))");
	private static final List<String> SPAN_UNITS = List.of("개월", "년", "일", "주", "배", "℃");
	/** "5월 12일"의 12일은 날짜다 */
	private static final Pattern DATE_MONTH = Pattern.compile("\\d\\s*월\\s*$");
	private static final int CALENDAR_YEAR = 1900;
	private static final int WHOLE_YEAR_DAYS = 365;
	/** 범위의 앞 숫자: "10~20%"의 10 */
	private static final Pattern RANGE_HEAD = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*[~∼～〜–-]\\s*$");
	private static final Pattern LEADING_NUMBER = Pattern.compile("^\\d[\\d,]*(?:\\.\\d+)?");

	private static final Map<String, String> COUNT_ALIASES = Map.of("개입", "개", "곳", "개", "군데", "개");
	private static final List<String> COUNT_UNITS = List.of("개입", "군데", "가지", "박스", "세트", "켤레", "캡슐", "개", "명", "건", "회",
			"석", "곳", "종", "매", "병", "포", "장", "팩", "벌", "분");
	private static final String COUNT_UNIT = "\\s*(?:여\\s*)?(" + String.join("|", COUNT_UNITS) + ")";
	/** "1만 2천 개", "1억 2천만 명" */
	private static final Pattern COUNT_TWO_PART = Pattern.compile("(\\d[\\d,]*)\\s*(억|만)\\s*(\\d[\\d,]*)\\s*(천|백|십)?(만|천|백)?" + COUNT_UNIT);
	private static final Pattern COUNT = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)\\s*(천|백|십)?(억|만|천|백)?" + COUNT_UNIT);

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
			if (free(taken, m)) take(found, taken, m, number(m.group(1)), "%", true);
		}
		for (Matcher m = MEASURE.matcher(text); m.find();) {
			if (!free(taken, m)) continue;
			Measure measure = MEASURES.get(m.group(2).toLowerCase(Locale.ROOT));
			take(found, taken, m, number(m.group(1)).multiply(new BigDecimal(measure.factor())), measure.unit(), true);
		}
		for (Matcher m = SPAN.matcher(text); m.find();) {
			if (!free(taken, m)) continue;
			BigDecimal amount = number(m.group(1));
			String unit = spanUnit(m);
			if (unit.equals("년") && amount.compareTo(BigDecimal.valueOf(CALENDAR_YEAR)) >= 0) continue;
			if (unit.equals("일") && (amount.compareTo(BigDecimal.valueOf(WHOLE_YEAR_DAYS)) == 0 || DATE_MONTH.matcher(text.substring(0, m.start())).find())) continue;
			take(found, taken, m, amount, unit, true);
		}
		for (Matcher m = COUNT_TWO_PART.matcher(text); m.find();) {
			if (!free(taken, m)) continue;
			BigDecimal upper = number(m.group(1)).multiply(scale(m.group(2)));
			BigDecimal lower = number(m.group(3)).multiply(scale(m.group(4))).multiply(scale(m.group(5)));
			take(found, taken, m, upper.add(lower), COUNT_ALIASES.getOrDefault(m.group(6), m.group(6)), true);
		}
		for (Matcher m = COUNT.matcher(text); m.find();) {
			if (!free(taken, m)) continue;
			BigDecimal amount = number(m.group(1)).multiply(scale(m.group(2))).multiply(scale(m.group(3)));
			String unit = COUNT_ALIASES.getOrDefault(m.group(4), m.group(4));
			take(found, taken, m, amount, unit, amount.compareTo(BigDecimal.valueOf(MIN_CHECKED_COUNT)) >= 0);
		}
		rangeHeads(text, found, taken);
		found.sort(Comparator.comparingInt(Reading::start));
		return List.copyOf(found);
	}

	private static String spanUnit(Matcher m) {
		for (int g = 2; g <= 7; g++) {
			if (m.group(g) != null) return SPAN_UNITS.get(g - 2);
		}
		throw new IllegalStateException("단위 없는 기간");
	}

	/** "10~20%"의 10처럼 단위 없이 범위 앞에 선 숫자를 뒤 숫자와 같은 단위·자릿수로 읽는다 ("1~2만 원" → 1만 원) */
	private static void rangeHeads(String text, List<Reading> found, List<int[]> taken) {
		for (Reading tail : List.copyOf(found)) {
			Matcher head = RANGE_HEAD.matcher(text.substring(0, tail.start()));
			Matcher own = LEADING_NUMBER.matcher(tail.text());
			if (!head.find() || !own.find()) continue;
			int at = head.start();
			if (taken.stream().anyMatch(span -> span[0] <= at && at < span[1])) continue;
			BigDecimal written = number(own.group());
			if (written.signum() == 0) continue;
			BigDecimal amount = number(head.group(1)).multiply(tail.amount()).divide(written, 6, java.math.RoundingMode.HALF_UP);
			found.add(new Reading(amount, tail.unit(), head.group(1), at, tail.checked() || amount.compareTo(BigDecimal.valueOf(MIN_CHECKED_COUNT)) >= 0));
			taken.add(new int[] { at, head.end(1) });
		}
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
