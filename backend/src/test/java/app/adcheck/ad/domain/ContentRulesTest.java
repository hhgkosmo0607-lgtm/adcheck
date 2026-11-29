package app.adcheck.ad.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;

/** 게시 장수의 경계와 응답에 쓰는 비용·일반 지식 값을 확인한다. */
class ContentRulesTest {
	@Test
	void carouselIncludesTwoAndTenCardsOnly() {
		for (int count : new int[] {0, 1, 2, 10, 11}) {
			var paths = IntStream.range(0, count).mapToObj(i -> "card-" + i).toList();
			assertThat(content(paths, null).hasPublishableCardCount()).as("%d장", count)
					.isEqualTo(count == 2 || count == 10);
		}
	}

	@Test
	void costKeepsMissingUsageAndAddsOnlyKnownCosts() {
		assertThat(content(List.of(), null).totalCostUsd()).isNull();
		assertThat(content(List.of(), List.of()).totalCostUsd()).isEqualByComparingTo("0");
		assertThat(content(List.of(), List.of(usage(null), usage("0.01"), usage("0.002"))).totalCostUsd())
				.isEqualByComparingTo("0.012");
	}

	@Test
	void knowledgeKeepsCardSlotAndTextOrderAndDetectsEdits() {
		var copy = new CopyResult(TemplateType.INFO, List.of(
				new CardCopy(1, CardRole.COVER, null, List.of(
						new SlotCopy("title", "일반 지식", List.of(), true),
						new SlotCopy("body", "제품 사실", List.of("f1"), false))),
				new CardCopy(2, CardRole.BENEFIT, null, List.of(
						new SlotCopy("body", "설명", List.of(), true)))), "캡션", List.of());
		assertThat(copy.knowledge()).containsExactly(
				new CopyResult.KnowledgeLine(1, "title", "일반 지식"), new CopyResult.KnowledgeLine(2, "body", "설명"));
		assertThat(copy.withCaption("바뀐 캡션").knowledge()).isEqualTo(copy.knowledge());
		var edited = copy.cards().getFirst().withSlot(new SlotCopy("title", "고친 지식", List.of(), true));
		assertThat(copy.withCards(List.of(edited, copy.cards().get(1))).knowledge()).isNotEqualTo(copy.knowledge());
	}

	private static LlmUsage usage(String cost) {
		return new LlmUsage(Stage.COPY, "가짜 모델", 0, 0, cost == null ? null : new BigDecimal(cost), 0);
	}

	private static Content content(List<String> paths, List<LlmUsage> usage) {
		return new Content(null, null, 1, null, null, paths, true, usage, null, null, null, null, null, null);
	}
}
