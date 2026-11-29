package app.adcheck.page.domain;

/**
 * 검수에서 찾은 한 곳.
 *
 * @param sectionIndex 구역 순번(0부터). 제목이나 글 전체에 대한 것이면 -1
 * @param blockIndex   블록 순번(0부터). 구역 제목이나 구역 전체에 대한 것이면 -1
 * @param found        틀린 낱말. 글에서 그대로 찾을 수 있는 글자다. 없을 수 있다
 * @param suggest      바꿀 값. 사실 목록의 답이 하나일 때만 있다
 */
public record Finding(Rule rule, Severity severity, int sectionIndex, int blockIndex, String found, String suggest,
		String message) {

	public static final int NONE = -1;

	public static Finding fail(Rule rule, int sectionIndex, int blockIndex, String found, String suggest, String message) {
		return new Finding(rule, Severity.FAIL, sectionIndex, blockIndex, found, suggest, message);
	}

	public static Finding check(Rule rule, int sectionIndex, int blockIndex, String found, String message) {
		return new Finding(rule, Severity.CHECK, sectionIndex, blockIndex, found, null, message);
	}

	public boolean blocks() {
		return severity != null && severity.blocks();
	}

	/** 블록 하나를 가리키는지 (제목·구역 제목·구역 전체가 아닌) */
	public boolean onBlock() {
		return sectionIndex >= 0 && blockIndex >= 0;
	}
}
