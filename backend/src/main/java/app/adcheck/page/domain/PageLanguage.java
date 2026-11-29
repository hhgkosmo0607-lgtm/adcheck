package app.adcheck.page.domain;

import app.adcheck.shared.domain.number.NumberReader;
import app.adcheck.shared.domain.number.KoreanNumbers;

/** 글의 언어에 맞는 숫자 읽기와 낱말 목록. 지금은 한국어만 있다. */
public record PageLanguage(NumberReader numbers, Lexicon words) {

	public static final PageLanguage KOREAN = new PageLanguage(new KoreanNumbers(), new KoreanLexicon());

	/** locale에 맞는 언어. 모르는 값은 한국어 */
	public static PageLanguage of(String locale) {
		return KOREAN;
	}
}
