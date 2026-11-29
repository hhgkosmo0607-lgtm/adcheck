package app.adcheck.page.domain;

import java.util.List;

/**
 * 만들 때 고른 것.
 *
 * @param includePrice 가격을 글에 넣을지
 * @param mustInclude  꼭 넣을 내용 (사용자가 직접 적은 글). 없을 수 있다
 * @param tone         말투 메모. 없을 수 있다
 * @param factCodes    글에 쓸 사실 번호. 비어 있으면 확정된 사실 전부
 * @param notices      글 끝에 붙일 필수 고지. AI가 쓰지 않고 코드가 붙인다
 */
public record PageOptions(boolean includePrice, String mustInclude, String tone, List<String> factCodes, List<String> notices) {

	public static final int MAX_NOTICES = 10;
	public static final int MAX_NOTICE_LENGTH = 200;

	public PageOptions {
		mustInclude = mustInclude == null || mustInclude.isBlank() ? null : mustInclude.strip();
		tone = tone == null || tone.isBlank() ? null : tone.strip();
		factCodes = clean(factCodes);
		notices = clean(notices);
	}

	/** 사실을 고르지 않고 고지도 없는 요청 (예전부터 있던 모양) */
	public PageOptions(boolean includePrice, String mustInclude, String tone) {
		this(includePrice, mustInclude, tone, null, null);
	}

	/** 빈 줄과 같은 줄을 버린다 */
	private static List<String> clean(List<String> lines) {
		return lines == null ? List.of() : lines.stream().filter(l -> l != null && !l.isBlank()).map(String::strip).distinct().toList();
	}
}
