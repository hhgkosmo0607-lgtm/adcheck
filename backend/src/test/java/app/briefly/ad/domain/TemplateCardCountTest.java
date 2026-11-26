package app.briefly.ad.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;


/** 카드 장수 조절: 표지·구매 안내는 항상 있고, 줄이면 덜 중요한 가운데 카드부터, 늘리면 구매 안내 앞에 더한다. */
class TemplateCardCountTest {

	@Test
	void photosHaveCoverThenOnlyEmptyPhotoCardsAndAreNeverRecommended() {
		var t = TemplateType.PHOTO_ONLY;
		assertThat(t.label()).isEqualTo("사진형");
		for (int n = 2; n <= 10; n++) {
			var cards = t.cards(n);
			assertThat(cards).hasSize(n);
			assertThat(cards.getFirst().role()).isEqualTo(CardRole.COVER);
			assertThat(cards.subList(1, n)).allSatisfy(c -> {
				assertThat(c.role()).isEqualTo(CardRole.PHOTO);
				assertThat(c.slots()).isEmpty();
				assertThat(c.photoKind()).isNotNull();
			});
		}
		for (var goal : Goal.values()) assertThat(TemplateType.recommendFor(goal)).doesNotContain(t);
		assertThatThrownBy(() -> t.cards(1)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> CardCount.forPhotos(1)).hasMessage("사진만 구성은 사진이 2장 이상 필요해요");
		assertThat(CardCount.forPhotos(2).value()).isEqualTo(2);
		assertThat(CardCount.forPhotos(10).value()).isEqualTo(10);
		assertThat(CardCount.forPhotos(12).value()).isEqualTo(10);
	}

	@Test
	void naturalLengthIsUnchanged() {
		for (var t : TemplateType.values()) assertThat(t.cards(t.cards().size())).isEqualTo(t.cards());
	}

	@Test
	void everyCountFromMinToTenKeepsCoverAndCtaAndTheKeyBenefitCard() {
		for (var t : TemplateType.values()) {
			if (!t.writesCardCopy()) continue;
			for (int n = t.minCards(); n <= TemplateType.MAX_CARDS; n++) {
				var cards = t.cards(n);
				assertThat(cards).as("%s %d장", t, n).hasSize(n);
				assertThat(cards.getFirst().role()).isEqualTo(CardRole.COVER);
				assertThat(cards.getLast().role()).isEqualTo(CardRole.CTA);
				// 핵심 메시지를 담을 장점(근거 필요) 칸이 하나는 있어야 한다
				assertThat(cards.stream().flatMap(c -> c.slots().stream()).anyMatch(SlotSpec::claim)).as("%s %d장 장점 카드", t, n).isTrue();
			}
		}
	}

	@Test
	void shrinkingDropsTheLeastImportantMiddleCardsFirst() {
		// 제품 소개형 8장 → 6장: 쓰는 법과 세 번째 장점이 빠진다 (고민·제품·장점 두 개는 남는다)
		var roles = TemplateType.PRODUCT_INTRO.cards(6).stream().map(CardSpec::role).toList();
		assertThat(roles).containsExactly(CardRole.COVER, CardRole.PROBLEM, CardRole.PRODUCT, CardRole.BENEFIT,
				CardRole.BENEFIT, CardRole.CTA);
		// 3장: 표지 · 핵심 장점 · 구매 안내
		assertThat(TemplateType.PRODUCT_INTRO.cards(3).stream().map(CardSpec::role).toList())
				.containsExactly(CardRole.COVER, CardRole.BENEFIT, CardRole.CTA);
	}

	@Test
	void growingAddsSameKindOfCardsBeforeTheCta() {
		var ten = TemplateType.PRODUCT_INTRO.cards(10);
		assertThat(ten.subList(0, 7)).isEqualTo(TemplateType.PRODUCT_INTRO.cards().subList(0, 7));
		assertThat(ten.get(7).role()).isEqualTo(CardRole.BENEFIT);
		assertThat(ten.get(8).role()).isEqualTo(CardRole.BENEFIT);
		assertThat(ten.getLast().role()).isEqualTo(CardRole.CTA);
		// 정보형은 지식 카드가 늘어난다
		assertThat(TemplateType.INFO.cards(9).stream().filter(c -> c.role() == CardRole.KNOWLEDGE).count()).isEqualTo(6);
	}

	@Test
	void outOfRangeIsRefused() {
		assertThatThrownBy(() -> TemplateType.PRODUCT_INTRO.cards(2)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> TemplateType.PRODUCT_INTRO.cards(11)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> TemplateType.INFO.cards(3)).hasMessageContaining("4~10");
	}
}
