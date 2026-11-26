package app.briefly.page.domain;

/**
 * 만들 때 고른 것.
 *
 * @param includePrice 가격을 글에 넣을지
 * @param mustInclude  꼭 넣을 내용 (사용자가 직접 적은 글). 없을 수 있다
 * @param tone         말투 메모. 없을 수 있다
 */
public record PageOptions(boolean includePrice, String mustInclude, String tone) {

	public PageOptions {
		mustInclude = mustInclude == null || mustInclude.isBlank() ? null : mustInclude.strip();
		tone = tone == null || tone.isBlank() ? null : tone.strip();
	}
}
