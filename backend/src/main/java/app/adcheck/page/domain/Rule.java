package app.adcheck.page.domain;

/** 검수 규칙. MEANING만 AI가 보고, 나머지는 코드가 본다. DISCLOSURE는 받은 글 검수(협찬 글)에서만 쓴다. */
public enum Rule {
	NUMBER("근거와 다른 숫자"),
	UNKNOWN_FACT("없는 사실 번호"),
	LEFTOVER("남은 작업 메모"),
	SUPERLATIVE("근거 없는 최상급·비교"),
	MEDICAL("질병·치료 표현"),
	FORBIDDEN("브랜드 금지 표현"),
	EMPTY("빈 구역·제목"),
	RETIRED_VALUE("이전 값"),
	MISSING_NOTICE("빠진 필수 고지"),
	DISCLOSURE("광고 표시 문구 없음"),
	MEANING("뜻이 사실과 다름");

	private final String label;

	Rule(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
