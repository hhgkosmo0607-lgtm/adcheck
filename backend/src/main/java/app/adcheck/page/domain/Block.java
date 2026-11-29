package app.adcheck.page.domain;

import java.util.List;

/**
 * 글의 가장 작은 단위. 문단·목록 한 줄·표 한 줄·안내 중 하나다.
 *
 * @param factIds 이 글이 기대는 사실 번호. 주장이 없는 연결 문장은 비어 있어도 된다
 */
public record Block(BlockType type, String text, List<String> factIds) {

	public Block {
		type = type == null ? BlockType.TEXT : type;
		text = text == null ? "" : text.strip();
		factIds = factIds == null ? List.of() : factIds.stream().filter(id -> id != null && !id.isBlank()).map(String::strip).toList();
	}

	/** 근거 번호 없는 보통 문단 */
	public static Block text(String text) {
		return new Block(BlockType.TEXT, text, null);
	}

	/** 사실 번호를 단 보통 문단 */
	public static Block text(String text, List<String> factIds) {
		return new Block(BlockType.TEXT, text, factIds);
	}

	public Block withText(String text) {
		return new Block(type, text, factIds);
	}

	/** 표 줄의 이름 ("이름|값"의 앞). 표 줄이 아니면 빈 글 */
	public String label() {
		int bar = text.indexOf('|');
		return type.specRow() && bar >= 0 ? text.substring(0, bar).strip() : "";
	}

	/** 표 줄의 값 ("이름|값"의 뒤). 표 줄이 아니면 글 전체 */
	public String value() {
		int bar = text.indexOf('|');
		return type.specRow() && bar >= 0 ? text.substring(bar + 1).strip() : text;
	}
}
