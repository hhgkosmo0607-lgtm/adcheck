package app.adcheck.ad.application.content;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.CoverOption;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.support.Samples;

/** 문장 고치기 저장 경로에서 표지와 다른 안을 서로 바꾼다. */
class ContentCoverOptionsTest {

	@Test
	void choosingOptionSwapsOriginalCoverAndKeepsSelectedFacts() {
		var sample = Samples.productIntro();
		var chosen = new CoverOption("QUESTION", "출근길 커피는?", "새 부제", List.of("fact_01"));
		var other = new CoverOption("SCENE", "가방 속 텀블러", "다른 부제", List.of());
		var copy = new CopyResult(sample.template(), sample.cards(), sample.caption(), sample.hashtags(), List.of(chosen, other));
		var edited = EditCopy.apply(copy, edit(chosen.title(), chosen.subtitle()));
		assertThat(edited.cards().getFirst().text("title")).isEqualTo(chosen.title());
		assertThat(edited.cards().getFirst().slot("title").factIds()).containsExactly("fact_01");
		assertThat(edited.coverOptions()).hasSize(2).doesNotContain(chosen).contains(other);
		var original = edited.coverOptions().getFirst();
		assertThat(original.title()).isEqualTo(sample.cards().getFirst().text("title"));
		assertThat(original.subtitle()).isEqualTo(sample.cards().getFirst().text("subtitle"));
		var back = EditCopy.apply(edited, edit(original.title(), original.subtitle()));
		assertThat(back.cards()).isEqualTo(sample.cards());
		assertThat(back.coverOptions().getFirst().title()).isEqualTo(chosen.title());
	}

	@Test
	void editingOtherTextKeepsCoverOptions() {
		var sample = Samples.productIntro();
		var copy = new CopyResult(sample.template(), sample.cards(), sample.caption(), sample.hashtags(),
				List.of(new CoverOption("QUESTION", "다른 표지", "부제", null)));
		var edited = EditCopy.apply(copy, new EditCopy.Edit(List.of(), "새 캡션", null, false));
		assertThat(edited.coverOptions()).isEqualTo(copy.coverOptions());
	}

	@Test
	void explicitOptionKeepsFactsAfterSmallTitleEdit() {
		var sample = Samples.productIntro();
		var chosen = new CoverOption("QUESTION", "출근길 커피는?", "새 부제", List.of("fact_02"));
		var copy = new CopyResult(sample.template(), sample.cards(), sample.caption(), sample.hashtags(), List.of(chosen));
		var edited = EditCopy.apply(copy, new EditCopy.Edit(
				List.of(new EditCopy.CardEdit(1, Map.of("title", "출근길 커피는요?", "subtitle", chosen.subtitle()))),
				null, null, false, 0));
		assertThat(edited.cards().getFirst().slot("title").factIds()).containsExactly("fact_02");
		assertThat(edited.cards().getFirst().slot("subtitle").factIds()).containsExactly("fact_02");
		assertThat(edited.coverOptions().getFirst().title()).isEqualTo(sample.cards().getFirst().text("title"));
		for (int index : List.of(-1, 1)) {
			assertThatThrownBy(() -> EditCopy.apply(copy, new EditCopy.Edit(List.of(), null, null, false, index)))
					.isInstanceOf(BadRequestException.class);
		}
	}

	private static EditCopy.Edit edit(String title, String subtitle) {
		return new EditCopy.Edit(List.of(new EditCopy.CardEdit(1, Map.of("title", title, "subtitle", subtitle))),
				null, null, false);
	}
}
