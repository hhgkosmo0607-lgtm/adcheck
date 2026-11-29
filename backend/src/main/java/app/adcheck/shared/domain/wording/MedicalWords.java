package app.adcheck.shared.domain.wording;

import java.util.List;
import java.util.Locale;

/**
 * 질병 예방·치료를 암시하는 표현 목록. 일반 품목은 어떤 결과물(인스타 광고·블로그 글·상세페이지)에도 쓸 수 없다.
 * 인스타 법규 검수(ad)·글 검수(page)·사실 후보 거르기(catalog)가 같은 목록을 쓴다.
 */
public final class MedicalWords {

	public static final List<String> WORDS = List.of(
			"치료", "완치", "치유", "질병", "질환", "염증", "처방", "의약", "약효", "특효", "면역력", "항암",
			"혈압", "혈당", "당뇨", "아토피", "부작용 없", "부작용없", "부작용 제로");

	private MedicalWords() {
	}

	/** 목록 중 문장에 든 것 (대소문자 무시) */
	public static List<String> in(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		return WORDS.stream().filter(lower::contains).toList();
	}
}
