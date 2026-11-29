package app.adcheck.page.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** 구역 순서 바꾸기·지우기와 필수 고지가 든 구역 알아보기. */
class PageDraftTest {

	private static final PageDraft DRAFT = new PageDraft("제목", List.of(
			new Section(SectionKind.HERO, "대표", null, List.of(BlockType.TEXT.of("대표 글"))),
			new Section(SectionKind.FEATURE, "특징", null, List.of(BlockType.TEXT.of("특징 글"))),
			new Section(SectionKind.PURCHASE, "구매 안내", null, List.of(BlockType.noticeOf("필수 고지"), BlockType.row("제품", "텀블러")))));

	private static List<String> headings(PageDraft draft) {
		return draft.sections().stream().map(Section::heading).toList();
	}

	@Test
	void reorderPutsSectionsInTheGivenOrder() {
		var moved = DRAFT.reordered(List.of(2, 0, 1)).orElseThrow();
		assertThat(headings(moved)).containsExactly("구매 안내", "대표", "특징");
		assertThat(moved.title()).isEqualTo("제목");
		assertThat(headings(DRAFT)).containsExactly("대표", "특징", "구매 안내");
	}

	@Test
	void reorderRefusesOrdersThatDoNotNameEverySectionOnce() {
		assertThat(DRAFT.reordered(List.of(0, 1))).isEmpty();
		assertThat(DRAFT.reordered(List.of(0, 1, 1))).isEmpty();
		assertThat(DRAFT.reordered(List.of(0, 1, 3))).isEmpty();
		assertThat(DRAFT.reordered(List.of(0, 1, -1))).isEmpty();
		assertThat(DRAFT.reordered(Arrays.asList(0, 1, null))).isEmpty();
		assertThat(DRAFT.reordered(null)).isEmpty();
	}

	@Test
	void removeSectionDropsOnlyThatSection() {
		assertThat(headings(DRAFT.withoutSection(1))).containsExactly("대표", "구매 안내");
		assertThat(DRAFT.section(3)).isEmpty();
		assertThat(DRAFT.section(-1)).isEmpty();
		assertThat(DRAFT.section(1).orElseThrow().heading()).isEqualTo("특징");
	}

	@Test
	void sectionWithRequiredNoticeIsMarked() {
		assertThat(DRAFT.sections()).extracting(Section::hasNotice).containsExactly(false, false, true);
	}
}
