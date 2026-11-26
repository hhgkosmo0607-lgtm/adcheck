package app.briefly.ad.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 카드 표시 정책과 문안의 구매 안내 중복을 검사한다. */
class CardPolishTest {

	@Test
	void brandAppearsOnlyAtBeginningAndEnd() {
		for (var role : CardRole.values()) {
			assertThat(role.showsBrand()).as(role.name())
					.isEqualTo(role == CardRole.COVER || role == CardRole.CTA);
			assertThat(role.adaptsPhotoPanel()).as(role.name()).isEqualTo(role == CardRole.BENEFIT);
		}
	}

	@Test
	void profileLinkInAnyCopySlotSuppressesFixedLine() {
		for (String name : List.of("title", "subtitle", "body")) {
			for (String text : List.of("프로필 링크에서 확인해 보세요", "프로필링크 확인", "프로필\n링크 확인")) {
				var card = new CardCopy(1, CardRole.CTA, null, List.of(new SlotCopy(name, text, List.of(), false)));
				assertThat(card.needsProfileLink()).as(name + ": " + text).isFalse();
			}
		}
		assertThat(new CardCopy(1, CardRole.CTA, null, null).needsProfileLink()).isTrue();
		assertThat(new CardCopy(1, CardRole.CTA, null, List.of(
				new SlotCopy("body", "마음에 드는 색을 골라 보세요", List.of(), false),
				new SlotCopy("subtitle", null, List.of(), false))).needsProfileLink()).isTrue();
	}
}
