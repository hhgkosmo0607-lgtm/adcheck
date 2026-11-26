package app.briefly.publishing.application;

import app.briefly.publishing.domain.*;
import app.briefly.publishing.application.*;
import app.briefly.publishing.adapter.out.instagram.InstagramClient;
import app.briefly.publishing.application.port.InstagramException;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.support.Samples;

/** 기존 광고의 해시태그 한도와 캡션·광고 표시·카드 대체 텍스트를 확인한다. 인스타 API는 부르지 않는다. */
class PublishTextTest {

	private static final List<String> TAGS = List.of("#t1", "#t2", "#t3", "#t4", "#t5", "#t6", "#t7", "#t8");

	@Test
	void captionUsesOnlyFirstFiveHashtags() {
		var content = content("본문");
		assertThat(PublishText.caption(content, IgAccount.Nature.OFFICIAL))
				.isEqualTo("본문\n\n#t1 #t2 #t3 #t4 #t5");
		assertThat(content.copy().hashtags()).isEqualTo(TAGS);
	}

	@Test
	void promotionCaptionKeepsAdLabelWithoutRepeatingIt() {
		String expected = "광고\n본문\n\n#t1 #t2 #t3 #t4 #t5";
		assertThat(PublishText.caption(content("본문"), IgAccount.Nature.PROMOTION)).isEqualTo(expected);
		assertThat(PublishText.caption(content("광고\n본문"), IgAccount.Nature.PROMOTION)).isEqualTo(expected);
	}

	@Test
	void longPromotionCaptionDropsLastHashtagsToFit2200CodePoints() {
		// 이모지도 한 글자로 센다. 광고 표시·줄바꿈을 합치면 태그 두 개까지 정확히 2,200자.
		String body = "😀".repeat(2188);
		String caption = PublishText.caption(content(body), IgAccount.Nature.PROMOTION);
		assertThat(caption).isEqualTo("광고\n" + body + "\n\n#t1 #t2");
		assertThat(caption.codePointCount(0, caption.length())).isEqualTo(2200);
		// 본문만으로 한도에 닿으면 태그와 태그 앞 줄바꿈을 모두 뺀다.
		assertThat(PublishText.caption(content("가".repeat(2197)), IgAccount.Nature.PROMOTION))
				.isEqualTo("광고\n" + "가".repeat(2197));
	}

	@Test
	void altTextsKeepSlotOrderAndSkipBlankTextAndMissingCards() {
		assertThat(PublishText.altTexts(withCards(List.of(
				card("  제목  ", "\n  ", null, "부제\r\n다음 줄", "본문\n끝"), card()), 3)))
				.containsExactly("제목 부제 다음 줄 본문 끝", "", "");
		// 이미지보다 카피가 많으면 실제 게시할 이미지 수만큼만 만든다.
		assertThat(PublishText.altTexts(withCards(List.of(card("첫 장"), card("둘째 장")), 1)))
				.containsExactly("첫 장");
	}

	@Test
	void altTextsLimitTo1000CodePointsIncludingEllipsis() {
		String exact = "😀".repeat(1000);
		assertThat(PublishText.altTexts(withCards(List.of(card(exact)), 1))).containsExactly(exact);
		String shortened = PublishText.altTexts(withCards(List.of(card(exact + "가")), 1)).getFirst();
		assertThat(shortened).isEqualTo("😀".repeat(999) + "…");
		assertThat(shortened.codePointCount(0, shortened.length())).isEqualTo(1000);
	}

	private static CardCopy card(String... texts) {
		var slots = new java.util.ArrayList<SlotCopy>();
		for (int i = 0; i < texts.length; i++) slots.add(new SlotCopy("slot" + i, texts[i], List.of(), false));
		return new CardCopy(1, null, null, slots);
	}

	private static Content withCards(List<CardCopy> cards, int images) {
		var copy = new CopyResult(Samples.productIntro().template(), cards, "", List.of());
		return new Content(null, null, 1, null, copy, java.util.Collections.nCopies(images, "card.jpg"),
				true, List.of(), null, null, Content.Origin.GENERATE, null, null, null);
	}

	private static Content content(String caption) {
		var original = Samples.productIntro();
		var copy = new CopyResult(original.template(), original.cards(), caption, TAGS);
		return new Content(null, null, 1, null, copy, List.of(), true, List.of(), null, null,
				Content.Origin.GENERATE, null, null, null);
	}
}
