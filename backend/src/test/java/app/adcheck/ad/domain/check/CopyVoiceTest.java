package app.adcheck.ad.domain.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.support.Samples;

/** 사실 되풀이·번역투·마지막 카드 이름 반복의 부분 수정 위치를 확인한다. */
class CopyVoiceTest {
	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"폴리에스터 100%|폴리에스터 100% 원단을 사용하여 오랫동안 기본으로 사용하기 좋습니다.",
		"안정적인 길이 45cm|길이 45cm 백팩으로 착용했을 때 안정적인 실루엣을 유지합니다.",
		"상단 그랩 핸들|상단 그랩 핸들 설계로 이동 중에도 빠르게 집어 들 수 있습니다.",
		"매일 함께하는 16L 데이팩|블랙 컬러 백팩과 16L 용량으로 매일 부담 없이 착용합니다." })
	void factualTitlesRepeatEvenWithAddedFiller(String title, String body) {
		for (var role : List.of(CardRole.BENEFIT, CardRole.SCENE)) {
			assertThat(CopyQuality.repetitions(copy(card(1, role, title, body)), null))
					.anyMatch(p -> p.rule() == CopyRule.TITLE_REPEAT && p.slot().equals("body"));
		}
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
		"상단 그랩 핸들|버스에서 내릴 때 한 손으로 휙.",
		"16L 데이팩|오늘도 가볍게 나서는 길.",
		"오래 쓸 가방을 찾으시나요?|매일 손이 가는 기본 백팩." })
	void differentWordsForTheMomentPass(String title, String body) {
		assertThat(CopyQuality.repeats(title, body)).isFalse();
	}

	@Test
	void coverSubtitleCannotPreviewBenefitFact() {
		var cover = new CardCopy(1, CardRole.COVER, null, List.of(slot("title", "오래 쓸 가방을 찾으시나요?"), slot("subtitle", "폴리에스터 100% 원단으로 완성한 기본 백팩")));
		var copy = copy(cover, card(2, CardRole.BENEFIT, "폴리에스터 100%", "오늘도 가볍게 나서는 길."));
		assertThat(CopyQuality.repetitions(copy, null))
				.anyMatch(p -> p.card() == 1 && p.slot().equals("subtitle") && p.rule() == CopyRule.COVER_REPEAT);
		assertThat(CopyQuality.repeatsCover(copy)).isTrue();
		assertThat(CopyQuality.repetitions(copy.withCards(List.of(cover.withSlotText("subtitle", "매일 손이 가는 기본 백팩"), copy.cards().getLast())), null)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"원단을 사용하여 만들었어요", "소재를 사용하여 만들었어요", "블랙으로 완성한 가방", "설계로 편해요", "실루엣을 유지합니다", "형태를 유지합니다", "부담 없이 들어요", "기본으로 사용하기 좋습니다", "착용합니다", "제공합니다", "선사합니다", "돋보이게 합니다"})
	void manualStyleIsSlotQualityAndDoesNotBlockPublishing(String text) {
		var copy = copy(card(1, CardRole.BENEFIT, "매일 드는 가방", text));
		assertThat(CopyQuality.quality(copy, Samples.brief(TemplateType.MIXED), bagContext()))
				.anyMatch(p -> p.rule() == CopyRule.AI_STYLE && p.card() == 1 && p.slot().equals("body"));
		assertThat(CopyQuality.qualityNotices(copy, Samples.brief(TemplateType.MIXED), bagContext()))
				.isNotEmpty().allMatch(n -> n.kind() == CopyNotice.Kind.STYLE);
	}

	@Test
	void canDoNeedsTwoOccurrencesAndQuotesArePreserved() {
		var first = card(1, CardRole.BENEFIT, "손쉽게", "간편하게 정리할 수 있습니다");
		var second = card(2, CardRole.SCENE, "함께", "가볍게 외출할 수 있습니다");
		assertThat(quality(copy(first))).noneMatch(p -> p.rule() == CopyRule.AI_STYLE);
		assertThat(quality(copy(first, second)).stream().filter(p -> p.rule() == CopyRule.AI_STYLE))
				.extracting(Problem::card).containsExactly(1, 2);
		assertThat(quality(copy(card(1, CardRole.QUOTE, "후기", "선사합니다. 정리할 수 있습니다"),
				card(2, CardRole.TERMS, "조건", "제공합니다. 외출할 수 있습니다"))))
				.noneMatch(p -> p.rule() == CopyRule.AI_STYLE);
	}

	@ParameterizedTest
	@ValueSource(strings = {"지금 확인하기", "자세히 보기", "구매하기"})
	void purchaseButtonsAndNamesNeedOnlyTheirSlotsRewritten(String title) {
		var copy = copy(card(1, CardRole.CTA, title, "프로필 링크에서 디미트리블랙 맨티스 16 백팩을 확인합니다."));
		assertThat(quality(copy)).extracting(Problem::rule)
				.contains(CopyRule.PURCHASE_TITLE, CopyRule.PURCHASE_ACTION, CopyRule.NAME_REPEAT);
		assertThat(quality(copy)).filteredOn(p -> p.rule() == CopyRule.NAME_REPEAT)
				.singleElement().matches(p -> p.card() == 1 && p.slot().equals("body"));
	}

	@Test
	void invitationWithoutNamesPassesAndNamesOnOtherCardsAreAllowed() {
		assertThat(quality(copy(card(1, CardRole.CTA, "출근 가방, 이걸로 정리", "출근 가방 고민 끝, 프로필 링크에서 골라 보세요")))).isEmpty();
		for (String name : List.of("디미트리블랙", "맨티스 16 백팩", "맨티스16백팩")) {
			assertThat(quality(copy(card(1, CardRole.CTA, "가방을 골라요", name + "을 골라 보세요"))))
					.anyMatch(p -> p.rule() == CopyRule.NAME_REPEAT);
			assertThat(quality(copy(card(1, CardRole.PRODUCT, "가방 소개", name))))
					.noneMatch(p -> p.rule() == CopyRule.NAME_REPEAT);
		}
	}

	private static List<Problem> quality(CopyResult copy) {
		return CopyQuality.quality(copy, Samples.brief(TemplateType.MIXED), bagContext());
	}

	private static AdContext bagContext() {
		var brand = Samples.brand();
		var bagBrand = new AdBrand(brand.id(), "디미트리블랙", brand.target(), brand.tone(), brand.category(), brand.forbiddenTerms(), brand.design());
		return new AdContext(bagBrand, new AdProduct(Samples.PRODUCT_ID, Samples.BRAND_ID, "맨티스 16 백팩", null, null), List.of(), List.of());
	}

	private static SlotCopy slot(String name, String text) { return new SlotCopy(name, text, List.of(), false); }
	private static CardCopy card(int index, CardRole role, String title, String body) {
		return new CardCopy(index, role, null, List.of(slot("title", title), slot("body", body)));
	}
	private static CopyResult copy(CardCopy... cards) { return new CopyResult(TemplateType.MIXED, List.of(cards), null, List.of()); }
}
