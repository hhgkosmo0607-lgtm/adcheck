package app.adcheck.page.domain;

/**
 * 새 값으로 바뀐 이전 값. 글에 이 값이 남아 있으면 검수에서 걸린다.
 *
 * @param content 이전 값이 된 사실의 내용 ("보온 12시간")
 * @param current 대신 쓰는 지금 사실의 내용 ("보온 24시간"). 지워졌으면 null
 */
public record RetiredValue(String content, String current) {

	public RetiredValue {
		content = content == null ? "" : content;
	}
}
