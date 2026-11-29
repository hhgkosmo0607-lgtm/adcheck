package app.adcheck.ad.domain.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.look.CreativeEvidence;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.support.Samples;

/** 캡션의 반복·권유 경계와 캡션만 수정하는 규칙을 확인한다. */
class CaptionVoiceTest {
	private static final String BAD = """
			어떤 립 컬러가 나에게 어울릴지 고민될 때, 6가지 컬러 구성으로 취향에 맞는 색상을 골라봐.

			처음 화장품을 고를 때 어떤 색을 사야 할지 망설여졌다면 6가지 컬러 구성 중에서 내 마음에 드는 색상을 쉽게 찾아볼 수 있어.

			✔️ 6가지 컬러 구성
			✔️ 01 뮤트 헤이즈 컬러
			✔️ 02 체리로즈 젤리 컬러

			프로필 링크에서 자세한 컬러 구성을 확인해봐.

			처음 틴트를 고르는 친구에게 이 글을 공유해봐.
			""";
	private static final String GOOD = """
			뮤트 헤이즈부터 체리로즈 젤리까지, 틴트는 모두 6가지 색.

			01 뮤트 헤이즈, 02 체리로즈 젤리.
			나머지 색도 프로필 링크에서 확인해봐.
			""";

	@Test
	void actualCaptionNeedsOnlyCaptionRepairAndDoesNotBlockPublishing() {
		var copy = copy(BAD);
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		var issues = CaptionQuality.check(copy.caption(), brief);
		assertThat(issues).extracting(Problem::rule).containsExactly(CopyRule.CAPTION_REPEAT, CopyRule.AI_STYLE);
		assertThat(issues).allMatch(p -> p.card() == 0 && p.slot().equals("caption"));
		assertThat(new CopyRevision(copy, issues).repairable()).isTrue();
		var notices = CopyQuality.qualityNotices(copy, brief, Samples.ctx());
		assertThat(notices).allMatch(n -> n.kind() == CopyNotice.Kind.STYLE);
		assertThat(notices).anyMatch(n -> n.card() == 0 && n.text().equals(BAD));
		assertThat(new Content(null, null, 1, null, copy, List.of(), true, List.of(), null, null,
				Content.Origin.GENERATE, null, null, null, notices).needsCheck()).isFalse();
		var fixed = new CopyRevision(copy, issues).accept(copy(GOOD).withHashtags(List.of("#다른태그")), brief, Samples.ctx()).copy();
		assertThat(fixed.caption()).isEqualTo(GOOD.strip());
		assertThat(fixed.cards()).isEqualTo(copy.cards());
		assertThat(fixed.hashtags()).isEqualTo(copy.hashtags());
	}

	@ParameterizedTest
	@ValueSource(strings = {"상단 그랩 핸들. 상단 그랩 핸들. 상단 그랩 핸들.",
			"6가지 색. 모두 6가지. 총 6가지.", "립 컬러. 립 컬러. 립 컬러.", "350ml. 350 ml. 350ml.",
			"상단 그랩 핸들\n\n상단 그랩 핸들로 들어요.", "차분한 색감\n\n차분한 색감이에요.",
			"상단 그랩 핸들로 들어요.\n- 상단 그랩 핸들"})
	void repetitionCases(String caption) {
		assertThat(CaptionQuality.check(caption, Samples.brief(TemplateType.PRODUCT_INTRO)))
				.anyMatch(p -> p.rule() == CopyRule.CAPTION_REPEAT);
	}

	@ParameterizedTest
	@ValueSource(strings = {"이 글을 공유해봐.", "저장해 두세요.", "친구에게 공유하세요.", "친구에게 보내주세요.",
			"색을 골라봐.\n구성을 확인해봐.\n다른 색도 살펴봐.", "색을 골라봐. 구성을 확인해봐. 다른 색도 살펴봐.", "색을 고르세요.\n구성을 확인하세요.\n다른 색도 살펴보세요."})
	void clichesAndThreeInvitations(String caption) {
		assertThat(CaptionQuality.check(caption, Samples.brief(TemplateType.PRODUCT_INTRO)))
				.anyMatch(p -> p.rule() == CopyRule.AI_STYLE);
	}

	@ParameterizedTest
	@ValueSource(strings = {"상단 그랩 핸들. 상단 그랩 핸들.", "6가지 색 중 6가지.",
			"색을 골라봐.\n나머지도 확인해 보세요.", "뮤트 헤이즈, 체리로즈 젤리.\n- 모두 6가지 색\n- 색상 01과 02\n- 틴트", "#광고 #6가지 #6가지 #6가지"})
	void repetitionAndInvitationBoundariesPass(String caption) {
		assertThat(CaptionQuality.check(caption, Samples.brief(TemplateType.PRODUCT_INTRO))).isEmpty();
	}

	@Test
	void shortFactualCaptionAndEmptyCaptionPass() {
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		assertThat(CaptionQuality.check(GOOD, brief)).isEmpty();
		assertThat(CaptionQuality.check(null, brief)).isEmpty();
		assertThat(CaptionQuality.check("", brief)).isEmpty();
	}

	@Test
	void photoOnlyCaptionAlsoGetsQualityCheck() {
		assertThat(CopyQuality.quality(copy(BAD), Samples.brief(TemplateType.PHOTO_ONLY), Samples.ctx()))
				.extracting(Problem::rule).containsExactly(CopyRule.CAPTION_REPEAT, CopyRule.AI_STYLE);
	}

	@Test
	void requiredReviewIsExcludedEvenWhenItContainsRepetitionAndCliches() {
		var evidence = new CreativeEvidence(null,
				new CreativeEvidence.Review(Samples.PRODUCT_ID, BAD, "https://example.com/review", true), null);
		var choice = new CreativeChoice("choice-v1", CreativeChoice.Direction.REVIEW, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, evidence);
		var old = Samples.brief(TemplateType.PRODUCT_INTRO);
		var brief = Samples.createBrief(old.brandId(), old.productId(), old.goal(), old.template(), old.keyMessage(), old.keyFactId(), old.evidence(),
				old.target(), old.tone(), old.notes(), new Look(null, null, null, null, null, null, null, choice), old.genre(), old.cardCount());
		assertThat(CaptionQuality.check(GOOD + BAD + "https://example.com/review", brief)).isEmpty();
	}

	private static CopyResult copy(String caption) {
		return Samples.productIntro().withCaption(caption).withHashtags(List.of("#틴트", "#광고"));
	}
}
