package app.adcheck.ad.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** 옮기기 전 장수 계산의 결과와 오류 문구를 고정한다. */
class CardCountTest {
	@Test
	void autoCountFollowsFactsAndTemplateMinimum() {
		for (var template : TemplateType.values()) {
			if (template.cardsForPhotos()) continue;
			int[] facts = { 0, 1, 3, 10 };
			int[] expected = template == TemplateType.INFO ? new int[] { 4, 4, 5, 8 } : new int[] { 3, 3, 5, 8 };
			for (int i = 0; i < facts.length; i++) {
				assertThat(CardCount.auto(template, facts[i]).value()).as("%s 사실 %d개", template, facts[i]).isEqualTo(expected[i]);
			}
		}
	}

	@Test
	void photosDoNotIncreaseContentCount() {
		assertThat(CardCount.toFitPhotos(TemplateType.FASHION_LOOK, 6, 8).value()).isEqualTo(6);
		assertThat(CardCount.toFitPhotos(TemplateType.FASHION_LOOK, 6, 2).value()).isEqualTo(6);
		assertThat(CardCount.toFitPhotos(TemplateType.FASHION_LOOK, 6, 50).value()).isEqualTo(6);
		assertThat(CardCount.toFitPhotos(TemplateType.PRODUCT_INTRO, 3, 8).value()).isEqualTo(3);
		// 사진만 늘어도 글 카드를 늘리지 않는다.
		assertThat(CardCount.toFitPhotos(TemplateType.INFO, 4, 3).value()).isEqualTo(4);
		assertThat(CardCount.toFitPhotos(TemplateType.PRODUCT_INTRO, 0, 0).value()).isEqualTo(3);
	}

	@Test
	void subjectMinimumKeepsRoomForProductsAndTopic() {
		assertThat(CardCount.forSubject(TemplateType.PRODUCT_INTRO, subject(AdSubject.Mode.PRODUCTS, 2)).min()).isEqualTo(4);
		assertThat(CardCount.forSubject(TemplateType.PRODUCT_INTRO, subject(AdSubject.Mode.PRODUCTS, 8)).min()).isEqualTo(10);
		assertThat(CardCount.forSubject(TemplateType.INFO, subject(AdSubject.Mode.PRODUCTS, 1)).min()).isEqualTo(4);
		assertThat(CardCount.forSubject(TemplateType.INFO, subject(AdSubject.Mode.TOPIC, 0)).min()).isEqualTo(4);
		assertThat(CardCount.forSubject(TemplateType.INFO, subject(AdSubject.Mode.TOPIC, 2)).min()).isEqualTo(5);
		var range = CardCount.forSubject(TemplateType.INFO, subject(AdSubject.Mode.TOPIC, 7));
		assertThat(range.min()).isEqualTo(10);
		assertThat(range.max()).isEqualTo(10);
		assertThat(range.atLeast(CardCount.auto(TemplateType.INFO, 0)).value()).isEqualTo(10);
		assertThat(CardCount.forSubject(TemplateType.INFO, subject(AdSubject.Mode.TOPIC, 0))
				.atLeast(CardCount.auto(TemplateType.INFO, 10)).value()).isEqualTo(8);
	}

	@Test
	void subjectPhotosLeaveCoverAndClosingRoomAndKeepCurrentCount() {
		assertThat(CardCount.toFitSubjectPhotos(4, 5).value()).isEqualTo(7);
		assertThat(CardCount.toFitSubjectPhotos(8, 0).value()).isEqualTo(8);
		assertThat(CardCount.toFitSubjectPhotos(4, 15).value()).isEqualTo(10);
	}

	@Test
	void rangesKeepInclusiveBoundsAndOriginalMessages() {
		var range = CardCount.forTemplate(TemplateType.PRODUCT_INTRO);
		assertThat(range.contains(2)).isFalse();
		assertThat(range.contains(3)).isTrue();
		assertThat(range.contains(10)).isTrue();
		assertThat(range.contains(11)).isFalse();
		assertThat(range.templateMessage(TemplateType.PRODUCT_INTRO)).isEqualTo("제품 소개형은(는) 3~10장으로 만들 수 있어요");
		assertThat(CardCount.forTemplate(TemplateType.INFO).templateMessage(TemplateType.INFO)).isEqualTo("정보형은(는) 4~10장으로 만들 수 있어요");
		var subjectRange = CardCount.forSubject(TemplateType.INFO, subject(AdSubject.Mode.TOPIC, 2));
		assertThat(subjectRange.contains(4)).isFalse();
		assertThat(subjectRange.contains(5)).isTrue();
		assertThat(subjectRange.contains(10)).isTrue();
		assertThat(subjectRange.contains(11)).isFalse();
		assertThat(subjectRange.subjectMessage()).isEqualTo("고른 제품과 구성을 소개하려면 5~10장이 필요해요");
	}

	@Test
	void clampPreservesNullAndValidValues() {
		assertThat(CardCount.clamp(TemplateType.PRODUCT_INTRO, 2)).isEqualTo(3);
		assertThat(CardCount.clamp(TemplateType.PRODUCT_INTRO, 11)).isEqualTo(10);
		assertThat(CardCount.clamp(TemplateType.PRODUCT_INTRO, null)).isNull();
		assertThat(CardCount.clamp(TemplateType.PRODUCT_INTRO, 6)).isEqualTo(6);
		assertThat(CardCount.clamp(TemplateType.INFO, 2)).isEqualTo(4);
	}

	@Test
	void productContentFitsProvenFactsAndLookbookPhotos() {
		for (Integer requested : new Integer[] { null, 9 }) {
			int n = CardCount.forProduct(TemplateType.PRODUCT_INTRO, requested, 3, 10).value();
			assertThat(TemplateType.PRODUCT_INTRO.cards(n).stream().filter(c -> c.role().needsContentFact())).hasSize(3);
			assertThat(n).isEqualTo(6);
		}
		int look = CardCount.forProduct(TemplateType.FASHION_LOOK, 9, 8, 2).value();
		assertThat(TemplateType.FASHION_LOOK.cards(look).stream().filter(c -> c.role().needsContentFact())).hasSize(2);
		assertThat(CardCount.forProduct(TemplateType.FASHION_LOOK, 9, 0, 0).value()).isEqualTo(TemplateType.FASHION_LOOK.minCards());
	}

	private static AdSubject subject(AdSubject.Mode mode, int products) {
		List<UUID> ids = java.util.stream.IntStream.range(0, products).mapToObj(i -> UUID.randomUUID()).toList();
		return new AdSubject(mode, null, null, ids, List.of());
	}
}
