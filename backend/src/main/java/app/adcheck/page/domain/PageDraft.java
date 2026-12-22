package app.adcheck.page.domain;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/** 글 한 편의 초안: 제목과 구역들. 바꿀 때마다 새 값을 만든다. */
public record PageDraft(String title, List<Section> sections) {

	public static final PageDraft EMPTY = new PageDraft("", List.of());

	public PageDraft {
		title = title == null ? "" : title.strip();
		sections = sections == null ? List.of() : List.copyOf(sections);
		// 구역 이동·삭제·마지막 블록 삭제로 새로 맨 앞에 온 참고 이미지도 뺀다.
		if (!sections.isEmpty() && sections.getFirst().stockPhoto() != null) {
			var safe = new ArrayList<>(sections);
			safe.set(0, safe.getFirst().withStock(null));
			sections = List.copyOf(safe);
		}
	}

	public Optional<Block> block(int sectionIndex, int blockIndex) {
		if (sectionIndex < 0 || sectionIndex >= sections.size()) return Optional.empty();
		var blocks = sections.get(sectionIndex).blocks();
		return blockIndex < 0 || blockIndex >= blocks.size() ? Optional.empty() : Optional.of(blocks.get(blockIndex));
	}

	/** 그 구역이 코드가 채운 구역인지 (상세 정보·구매 안내·사이즈·전성분·원재료·영양정보). 없는 구역이면 false */
	public boolean filledByCode(int sectionIndex) {
		return section(sectionIndex).map(s -> s.kind().filledByCode()).orElse(false);
	}

	public Optional<Section> section(int sectionIndex) {
		return sectionIndex < 0 || sectionIndex >= sections.size() ? Optional.empty() : Optional.of(sections.get(sectionIndex));
	}

	/**
	 * 구역 순서를 바꾼 사본.
	 *
	 * @param order 새 순서. i번째 값은 새 i번째 자리에 놓을 지금 구역의 순번이다
	 * @return 모든 구역을 한 번씩 담지 않은 순서면 빈 값
	 */
	public Optional<PageDraft> reordered(List<Integer> order) {
		if (order == null || order.size() != sections.size() || new HashSet<>(order).size() != order.size()) return Optional.empty();
		var moved = new ArrayList<Section>();
		for (Integer from : order) {
			if (from == null || from < 0 || from >= sections.size()) return Optional.empty();
			moved.add(sections.get(from));
		}
		return Optional.of(new PageDraft(title, moved));
	}

	/** 구역 하나를 지운 사본 */
	public PageDraft withoutSection(int sectionIndex) {
		var rest = new ArrayList<>(sections);
		rest.remove(sectionIndex);
		return new PageDraft(title, rest);
	}

	public PageDraft withTitle(String title) {
		return new PageDraft(title, sections);
	}

	/** 블록 하나를 바꾼 사본 */
	public PageDraft withBlock(int sectionIndex, int blockIndex, Block block) {
		var blocks = new ArrayList<>(sections.get(sectionIndex).blocks());
		blocks.set(blockIndex, block);
		return withSection(sectionIndex, sections.get(sectionIndex).withBlocks(blocks));
	}

	/** 블록 하나를 지운 사본. 구역에 블록이 남지 않으면 구역도 지운다 */
	public PageDraft withoutBlock(int sectionIndex, int blockIndex) {
		var blocks = new ArrayList<>(sections.get(sectionIndex).blocks());
		blocks.remove(blockIndex);
		if (!blocks.isEmpty()) return withSection(sectionIndex, sections.get(sectionIndex).withBlocks(blocks));
		var rest = new ArrayList<>(sections);
		rest.remove(sectionIndex);
		return new PageDraft(title, rest);
	}

	public PageDraft withSection(int sectionIndex, Section section) {
		var changed = new ArrayList<>(sections);
		changed.set(sectionIndex, section);
		return new PageDraft(title, changed);
	}

	/** 읽는 사람이 보는 글 전체 (제목·구역 제목·블록을 줄마다) */
	public String text() {
		var out = new StringBuilder(title);
		for (Section section : sections) {
			if (section.heading() != null) out.append('\n').append(section.heading());
			for (Block block : section.blocks()) out.append('\n').append(block.text());
		}
		return out.toString();
	}
}
