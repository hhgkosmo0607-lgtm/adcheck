package app.adcheck.catalog.domain;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import app.adcheck.shared.domain.number.NumberReader.Reading;

/** 한 제품 안에서 비교할 수 있는 단일 수치와, 중복 안내용 문장. 원문과 출처는 바꾸지 않는다. */
record FactMeaning(String attribute, Reading value, DuplicateKey duplicateKey) {

	/** 수치가 여러 개면 값이 서로 뒤바뀐 문장을 구별하도록 등장 순서도 보존한다. */
	record DuplicateKey(String text, List<String> values) {
		DuplicateKey {
			values = List.copyOf(values);
		}
	}

	private static final Pattern PUNCTUATION = Pattern.compile("[,，:：!。()（）\\[\\]\"'“”‘’]|(?<!\\d)\\.|\\.(?!\\d)");
	private static final Pattern END = Pattern.compile(
			"(?:입니다|이다|이에요|예요|(?<=\\s|#|[이가은는])(?:있다|있습니다|있어요|된다|됩니다|돼요|가능(?:하다|합니다|해요)?))$");
	// '할인가'의 '가'를 조사로 지우면 할인 금액과 판매 가격을 혼동한다.
	private static final Pattern PARTICLE = Pattern.compile("(?<=[가-힣]{2}|#)(?:은|는|이|(?<!할인|판매|소비자)가|을|를|의)(?=\\s|#|$)");
	private static final Set<String> PARTS = Set.of("본체", "뚜껑", "캡", "케이스", "커버", "파우치", "스트랩", "끈", "어깨끈",
			"손잡이", "안감", "겉감", "리필", "충전기", "어댑터", "배터리", "용기", "병", "박스", "포장", "구성품", "세트",
			"1회", "제공량", "개당", "낱개", "1개", "1팩", "내용량", "총");
	private static final Pattern MEASURE = Pattern.compile(
			"(.*?)(무게|중량|내용량|용량|크기|사이즈|가로|세로|폭|높이|길이|두께|가격|판매가|정가|할인가|소비자가|단가"
			+ "|할인율|소비전력|출력|전압|열량|보증기간|사용기간)"
			+ "(?:은|는|이|가)?(?:약)?#(?:(?:으)?로(?:가벼워요|가볍다|가볍습니다)|입니다|이다|이에요|예요)?");

	static FactMeaning read(String content, List<Reading> readings) {
		String shape = maskNumbers(content, readings);
		var key = duplicateKey(shape, readings);
		// 맨 앞의 '1회' 같은 조건 외에 숫자가 여럿이면 어느 속성의 값인지 추측하지 않는다.
		boolean counted = readings.size() == 2 && readings.getFirst().start() == 0 && PARTS.contains(readings.getFirst().key());
		if (readings.size() != 1 && !counted) return new FactMeaning(null, null, key);
		if (counted) shape = shape.substring(1).strip();
		Reading value = readings.getLast();
		String compact = DocumentFacts.squash(shape).replaceAll("[.!。]+$", "").replace(":", "").replace("：", "");
		var measure = MEASURE.matcher(compact);
		if (measure.matches() && value.checked()) {
			String name = attribute(measure.group(2), value.unit());
			String scope = measure.group(1);
			if (name != null && !scope.matches(".*[0-9#~×].*")) {
				String target = scopeOf(scope, shape);
				if (counted) target = readings.getFirst().key() + target;
				return new FactMeaning(target + ":" + name, value, key);
			}
		}
		return new FactMeaning(null, counted ? null : value, key);
	}

	/** 제품명은 이미 뺐다. 남은 한 낱말은 부품·조건이 아니면 이 제품을 가리키는 말로 본다. */
	private static String scopeOf(String scope, String shape) {
		if (scope.isEmpty() || PARTS.contains(scope)) return scope;
		String noun = scope.replaceFirst("(?:에는|의|은|는|이|가|에)$", "");
		if (PARTS.contains(noun)) return noun;
		// 공백을 지운 뒤에는 여러 낱말로 된 조건도 한 낱말처럼 보이므로 원문의 경계를 확인한다.
		String first = shape.split("[\\s\\u00a0:：]", 2)[0];
		return scope.matches("\\p{L}+") && DocumentFacts.squash(first).startsWith(scope) ? "" : scope;
	}

	private static String maskNumbers(String content, List<Reading> readings) {
		var text = new StringBuilder();
		int start = 0;
		for (Reading value : readings) {
			text.append(content, start, value.start()).append('#');
			start = value.start() + value.text().length();
			// 숫자 읽기가 "5개입니다"의 "개입"까지 포장 단위로 읽은 경우 어미를 복원한다.
			if (value.text().endsWith("개입") && content.startsWith("니다", start)) start--;
		}
		return text.append(content, start, content.length()).toString();
	}

	private static DuplicateKey duplicateKey(String shape, List<Reading> readings) {
		// 조사 경계를 확인한 뒤 공백을 없앤다. 부호·범위와 수치의 자리는 남긴다.
		String text = PUNCTUATION.matcher(shape).replaceAll(" ").strip();
		text = END.matcher(text).replaceFirst("").strip();
		text = DocumentFacts.squash(PARTICLE.matcher(text).replaceAll(""));
		// 부피 단위만으로 용량을 표시할 수 있다. 다른 대상이나 조건이 붙으면 그대로 둔다.
		if (text.equals("용량#") && readings.size() == 1 && readings.getFirst().unit().equals("ml")) text = "#";
		if (text.isBlank()) text = DocumentFacts.squash(shape);
		return new DuplicateKey(text, readings.stream().map(Reading::key).toList());
	}

	private static String attribute(String word, String unit) {
		return switch (word) {
			case "무게", "중량" -> Set.of("g", "mg").contains(unit) ? "무게" : null;
			case "용량", "내용량" -> Set.of("ml", "g", "mAh", "MB", "GB", "TB").contains(unit) ? word : null;
			case "가격", "판매가" -> unit.equals("원") ? "가격" : null;
			case "정가", "할인가", "소비자가", "단가" -> unit.equals("원") ? word : null;
			case "할인율" -> unit.equals("%") ? word : null;
			case "소비전력", "출력" -> unit.equals("W") ? word : null;
			case "전압" -> unit.equals("V") ? word : null;
			case "열량" -> unit.equals("kcal") ? word : null;
			case "보증기간", "사용기간" -> Set.of("년", "개월", "주", "일").contains(unit) ? word : null;
			case "크기", "사이즈" -> Set.of("mm", "인치").contains(unit) ? "크기" : null;
			default -> Set.of("mm", "인치").contains(unit) ? word : null;
		};
	}
}
