package app.adcheck.page.domain;

/**
 * 사실 목록의 한 줄. 글은 이 번호(code)로만 사실을 가리킨다.
 *
 * @param evidence 근거 문장. 없을 수 있다
 */
public record Fact(String code, String content, String evidence) {

	public Fact {
		content = content == null ? "" : content;
		evidence = evidence == null ? "" : evidence;
	}

	/** 숫자·낱말을 대조할 글: 내용과 근거 문장 */
	public String text() {
		return evidence.isEmpty() ? content : content + "\n" + evidence;
	}
}
