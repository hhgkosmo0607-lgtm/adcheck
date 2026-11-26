package app.briefly.ad.domain.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.support.Samples;

class CopyValidatorTest {

	@Test
	void samplesPass() {
		assertThat(CopyValidator.validate(Samples.productIntro(), Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx())).isEmpty();
		assertThat(CopyValidator.validate(Samples.info(), Samples.brief(TemplateType.INFO), Samples.ctx())).isEmpty();
	}

	@Test
	void wrongCardCountFails() {
		var c = Samples.productIntro();
		var cut = new CopyResult(c.template(), c.cards().subList(0, 7), c.caption(), c.hashtags());
		assertThat(rules(cut)).containsExactly("카드 수");
	}

	@Test
	void overLengthFails() {
		assertThat(rules(replaceSlot(4, new SlotCopy("body", "가".repeat(71), List.of("fact_01"), false))))
				.containsExactly("글자 수");
	}

	@Test
	void generalBenefitWithoutFactIdPasses() {
		assertThat(rules(replaceSlot(5, new SlotCopy("body", "편하게 들기 좋아요", List.of(), false)))).doesNotContain("근거 번호");
	}

	@Test
	void unknownOrUnprovenFactFails() {
		assertThat(rules(replaceSlot(5, new SlotCopy("body", "가볍게", List.of("fact_99"), false)))).contains("없는 사실 번호");
		assertThat(rules(replaceSlot(5, new SlotCopy("body", "새지 않아요", List.of("fact_04"), false)))).contains("근거 없는 사실");
	}

	@Test
	void generalKnowledgeOnlyAllowedOnKnowledgeCards() {
		assertThat(rules(replaceSlot(5, new SlotCopy("body", "가볍게", List.of(), true)))).contains("일반 지식");
	}

	@Test
	void keyMessageMustBeUsed() {
		var p = replaceSlot(4, new SlotCopy("body", "가볍게 다녀요", List.of("fact_02"), false));
		var cards = new ArrayList<>(p.cards());
		cards.set(0, cards.getFirst().withSlotText("subtitle", "매일 드는 텀블러"));
		cards.set(3, cards.get(3).withSlotText("title", "가벼운 무게"));
		assertThat(rules(p.withCards(cards))).containsExactly("핵심 메시지");
	}

	@Test
	void captionAndHashtagLimits() {
		var c = Samples.productIntro();
		var tags = new ArrayList<String>();
		for (int i = 0; i < 6; i++) tags.add("#t" + i);
		var bad = new CopyResult(c.template(), c.cards(), "가".repeat(2201), tags);
		assertThat(rules(bad)).containsExactlyInAnyOrder("캡션 길이", "해시태그 수");
	}

	private static List<String> rules(CopyResult copy) {
		return CopyValidator.validate(copy, Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx()).stream()
				.map(Problem::ruleLabel).toList();
	}

	static CopyResult replaceSlot(int cardIndex, SlotCopy slot) {
		var c = Samples.productIntro();
		var cards = new ArrayList<>(c.cards());
		CardCopy card = cards.get(cardIndex - 1);
		var slots = new ArrayList<>(card.slots().stream().filter(s -> !s.name().equals(slot.name())).toList());
		slots.add(slot);
		cards.set(cardIndex - 1, new CardCopy(card.index(), card.role(), card.photoKind(), slots));
		return new CopyResult(c.template(), cards, c.caption(), c.hashtags());
	}

	@Test
	void bodyRepeatingTitleIsFlagged() {
		org.junit.jupiter.api.Assertions.assertTrue(CopyQuality.repeats("깃이 있는 카라", "깃이 있는 카라 디자인이에요."));
		org.junit.jupiter.api.Assertions.assertFalse(CopyQuality.repeats("카라", "깃이 있는 디자인이에요."));
		org.junit.jupiter.api.Assertions.assertFalse(CopyQuality.repeats("앞면", "앞면 포켓"));
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.CsvSource(delimiter = '|', value = {
		"램스킨 레더 소재|램스킨 레더 소재를 사용하여 제작되었습니다.",
		"지퍼 여밈|지퍼 여밈 스타일입니다", "버섯 모양의 디자인|버섯 모양의 디자인 조명입니다.",
		"상단 손잡이|상단에 손잡이가 구성된 모습", "소로나 원단 사용|소로나 원단을 사용하여 제작된 에센셜 M-65 피쉬테일 롱 파카입니다.",
		"상단 손잡이|손잡이가 상단에 있어요", "숏 패딩 디자인|숏 패딩", "브라운 하프 코트|브라운 색상의 하프 코트" })
	void actualRepeatedSentences(String title, String body) {
		assertThat(CopyQuality.repeats(title, body)).isTrue();
	}

	@Test
	void usefulBodyAddsMeaningAndDoesNotRepeatTitle() {
		assertThat(CopyQuality.repeats("상단 손잡이", "넉넉한 손잡이로 편하게 들어요")).isFalse();
		assertThat(CopyQuality.repeats("밑단 조절 끈", "끈을 조여 원하는 핏으로 다듬을 수 있습니다.")).isFalse();
	}

	@Test
	void coverSubtitleAndBenefitAndClosingRepetitionsAreLocated() {
		var base = Samples.productIntro();
		var cards = new ArrayList<>(base.cards());
		cards.set(0, cards.getFirst().withSlotText("title", "소로나 원단").withSlotText("subtitle", "소로나 원단 사용"));
		cards.set(3, cards.get(3).withSlotText("title", "소로나 원단").withSlotText("body", "소로나 원단 소재입니다"));
		cards.set(7, cards.getLast().withSlotText("title", "구매 안내").withSlotText("body", cards.get(4).text("body")));
		var issues = CopyQuality.repetitions(base.withCards(cards), null);
		assertThat(issues).anyMatch(p -> p.card() == 1 && p.slot().equals("subtitle"));
		assertThat(issues).anyMatch(p -> p.card() == 4 && p.ruleLabel().equals("표지 반복"));
		assertThat(issues).anyMatch(p -> p.card() == 8 && p.ruleLabel().equals("앞 카드 반복"));
		assertThat(issues).extracting(Problem::ruleLabel).contains("구매 안내 제목", "구매 행동");
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {"구매 안내", "프로필 링크 안내", "구매 정보"})
	void roleNamesAndNonActionClosingAreRepaired(String title) {
		var copy = replaceSlot(8, new SlotCopy("title", title, List.of(), false));
		var cards = new ArrayList<>(copy.cards());
		cards.set(7, cards.getLast().withSlotText("body", "다양한 수납공간을 갖춘 백팩입니다."));
		assertThat(CopyQuality.repetitions(copy.withCards(cards), null)).extracting(Problem::ruleLabel).contains("구매 안내 제목", "구매 행동");
		assertThat(CopyQuality.repetitions(copy.withCards(List.of(cards.getLast().withSlotText("title", "내 가방을 골라요").withSlotText("body", "원하는 색상을 확인해 보세요"))), null)).isEmpty();
	}

	@Test
	void priceInPurchaseCardIsFlaggedBecauseTheBoxAlreadyShowsIt() {
		assertThat(CopyQuality.repetitions(Samples.productIntro(), "29,000원")).isEmpty();
		var withPrice = replaceSlot(8, new SlotCopy("title", "29,000원에 만나요", List.of(), false));
		assertThat(CopyQuality.repetitions(withPrice, "29,000원")).extracting(Problem::ruleLabel).containsExactly("가격 중복");
		// 가격이 없는 제품이면 검사하지 않는다
		assertThat(CopyQuality.repetitions(withPrice, null)).isEmpty();
	}
}
