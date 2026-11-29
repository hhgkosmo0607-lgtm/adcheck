package app.adcheck.ad.domain.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.MixedLayout;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.context.CreativeMaterials;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.look.CreativeEvidence;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.support.Samples;

/** 고치기 횟수를 다 쓴 문안을 코드가 종류별 정책으로 정리하는지 (AI 없이). */
class CopyFallbackTest {

	@Test
	void shortenCutsAtSentenceOrSpace() {
		assertThat(CopyFallback.shorten("가볍고 튼튼해요. 매일 들고 다니기 좋아요", 14)).isEqualTo("가볍고 튼튼해요.");
		assertThat(CopyFallback.shorten("아침 커피가 퇴근길까지 따뜻해요", 12)).isEqualTo("아침 커피가 퇴근길까지");
		assertThat(CopyFallback.shorten("가".repeat(30), 10)).hasSize(10);
		assertThat(CopyFallback.shorten("짧아요", 10)).isEqualTo("짧아요");
	}

	/** 후기 자료의 원문·출처를 캡션에 끝까지 안 쓰면 코드가 그대로 붙인다 */
	@Test
	void requiredReviewTextIsAddedToCaption() {
		var b = Samples.brief(TemplateType.PRODUCT_INTRO);
		var evidence = new CreativeEvidence(null, new CreativeEvidence.Review(Samples.PRODUCT_ID, "사진 속 모양이 좋아요", "https://example.com/review", true), null);
		var choice = new CreativeChoice("choice-v1", CreativeChoice.Direction.REVIEW, Set.of(CreativeChoice.Preference.FLOW),
				CreativeChoice.Layout.PHOTO_FIRST, evidence);
		var brief = Samples.createBrief(b.brandId(), b.productId(), b.goal(), b.template(), b.keyMessage(), b.keyFactId(), b.evidence(), b.target(),
				b.tone(), b.notes(), new Look(null, null, null, null, null, null, null, choice), b.genre(), b.cardCount());
		var ctx = CreativeMaterials.apply(Samples.ctx(), choice, null, LocalDate.of(2026, 10, 19));
		var copy = Samples.productIntro();
		assertThat(CopyValidator.validate(copy, brief, ctx)).isNotEmpty();
		var done = CopyFallback.complete(copy, brief, ctx, List.of());
		assertThat(done.copy().caption()).contains("사진 속 모양이 좋아요", "https://example.com/review");
		assertThat(CopyValidator.validate(done.copy(), brief, ctx)).isEmpty();
		assertThat(done.notices()).anyMatch(n -> n.kind() == CopyNotice.Kind.FIXED && "caption".equals(n.slot()));
	}

	/** 카드별 사실 사본이 없는 예전 혼합형 브리프: 카드를 빼지 않고 다른 카드가 쓰지 않은 사실 문장으로 바꾼다 */
	@Test
	void legacyMixedRepeatUsesUnusedFact() {
		var brief = Samples.createBrief(Samples.BRAND_ID, Samples.PRODUCT_ID, Goal.PURCHASE, TemplateType.MIXED, "보온 12시간", "fact_01",
				List.of("fact_01"), null, null, List.of(), Look.NONE, Genre.GOODS, null, null, new MixedLayout(3, false, null, null, null));
		var cards = new ArrayList<CardCopy>();
		cards.add(card(1, CardRole.COVER, slot("title", "오래 따뜻한 텀블러"), slot("subtitle", "하루 종일")));
		cards.add(card(2, CardRole.BENEFIT, slot("title", "12시간 보온"), slot("body", "오후까지 따뜻해요", "fact_01")));
		cards.add(card(3, CardRole.BENEFIT, slot("title", "가벼워요"), slot("body", "가방이 가벼워져요", "fact_02")));
		cards.add(card(4, CardRole.BENEFIT, slot("title", "또 가벼워요"), slot("body", "정말 가벼워요", "fact_02")));
		cards.add(card(5, CardRole.CTA, slot("title", "오늘부터"), slot("body", "프로필 링크에서 확인해요")));
		var copy = new CopyResult(TemplateType.MIXED, cards, "따뜻한 텀블러", List.of("#텀블러"));
		var done = CopyFallback.complete(copy, brief, Samples.ctx(), List.of());
		assertThat(done.copy().cards()).hasSize(5);
		assertThat(done.copy().cards().get(3).slot("body").factIds()).containsExactly("fact_03");
		assertThat(done.copy().cards().get(3).text("body")).isEqualTo("식기세척기 사용 가능");
		assertThat(CopyValidator.validate(done.copy(), done.brief(), Samples.ctx())).isEmpty();
	}

	/** 근거 있는 사실이 하나도 없으면 완성할 수 없다: 할 일을 쉬운 말로 알린다 */
	@Test
	void noUsableFactFailsWithWhatToDo() {
		var ctx = new AdContext(Samples.brand(), Samples.product(),
				List.of(new AdFact(UUID.randomUUID(), "fact_01", "보온 12시간", null)), List.of());
		var base = Samples.productIntro();
		var cards = new ArrayList<>(base.cards());
		cards.set(4, cards.get(4).withSlot(slot("body", "가방이 가벼워져요")));
		assertThatThrownBy(() -> CopyFallback.complete(base.withCards(cards), Samples.brief(TemplateType.PRODUCT_INTRO), ctx, List.of()))
				.isInstanceOf(CopyFallback.Incomplete.class)
				.hasMessageContaining("특징을 하나 더 적어 주세요");
	}

	/** 사용자가 고친 칸의 안내는 다음 버전에서 거두고, 뺀 카드 안내는 남긴다 */
	@Test
	void noticesFollowEditedCopy() {
		var copy = Samples.productIntro();
		var notices = List.of(
				new CopyNotice(CopyNotice.Kind.CHECK, 6, "body", copy.cards().get(5).text("body"), "확인해 주세요"),
				new CopyNotice(CopyNotice.Kind.FIXED, 0, "caption", copy.caption(), "줄였어요"),
				new CopyNotice(CopyNotice.Kind.DROPPED, 0, null, null, "특징 카드를 뺐어요"));
		var cards = new ArrayList<>(copy.cards());
		cards.set(5, cards.get(5).withSlotText("body", "사용자가 고친 문장"));
		assertThat(CopyNotice.carried(notices, copy.withCards(cards))).extracting(CopyNotice::kind)
				.containsExactly(CopyNotice.Kind.FIXED, CopyNotice.Kind.DROPPED);
		var content = new Content(UUID.randomUUID(), UUID.randomUUID(), 1, null, copy, List.of(), true, List.of(), 0L, null,
				Content.Origin.GENERATE, null, null, null, notices);
		assertThat(content.needsCheck()).isTrue();
	}

	private static CardCopy card(int index, CardRole role, SlotCopy... slots) {
		return new CardCopy(index, role, null, List.of(slots));
	}

	private static SlotCopy slot(String name, String text, String... facts) {
		return new SlotCopy(name, text, List.of(facts), false);
	}
}
