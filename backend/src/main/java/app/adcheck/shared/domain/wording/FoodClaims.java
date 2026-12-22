package app.adcheck.shared.domain.wording;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/**
 * 일반 식품을 건강기능식품·약처럼 보이게 하는 대표 표현만 거른다. 인스타 광고와 글에 같은 기준을 쓴다.
 * 면역력·혈당·의약·치료 등은 공통 MedicalWords에서 이미 잡는다. '약 10분' 같은 분량·시간은 허용한다.
 */
public final class FoodClaims {
	private static final Pattern CLAIM = Pattern.compile(
			"건강\\s*기능\\s*식품|다이어트\\s*효과|살이?\\s*빠(?:지는|져요|짐)"
					+ "|체중\\s*감량|체지방\\s*감소|(?<![가-힣])약\\s*(?:처럼|대신|같은)");

	private FoodClaims() {
	}

	public static List<String> in(String text) {
		return CLAIM.matcher(text).results().map(MatchResult::group).distinct().toList();
	}

	public static String message(String term) {
		return "일반 식품을 건강기능식품이나 약으로 오해할 수 있는 표현입니다: " + term;
	}
}
