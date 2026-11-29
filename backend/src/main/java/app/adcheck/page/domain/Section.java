package app.adcheck.page.domain;

import java.util.List;
import java.util.UUID;

/**
 * 글의 한 구역.
 *
 * @param heading 구역 제목. 없을 수 있다
 * @param photoId 이 구역에 붙인 제품 사진. 없을 수 있다
 */
public record Section(SectionKind kind, String heading, UUID photoId, List<Block> blocks) {

	public Section {
		heading = heading == null || heading.isBlank() ? null : heading.strip();
		blocks = blocks == null ? List.of() : List.copyOf(blocks);
	}

	public Section withBlocks(List<Block> blocks) {
		return new Section(kind, heading, photoId, blocks);
	}

	public Section withHeading(String heading) {
		return new Section(kind, heading, photoId, blocks);
	}

	public Section withPhoto(UUID photoId) {
		return new Section(kind, heading, photoId, blocks);
	}

	/** 코드가 붙인 필수 고지가 들어 있는지. 이런 구역은 지우지 않는다 (지우면 고지를 되살릴 길이 없다) */
	public boolean hasNotice() {
		return blocks.stream().anyMatch(b -> b.type().notice());
	}
}
