package app.adcheck.ad.domain.check;

import app.adcheck.support.Samples;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.CoverOption;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;

/** 실제 광고에서 발견한 상투어·권유·본문 끝맺음 반복을 재현한다. */
class StyleRulesTest {

	@ParameterizedTest
	@ValueSource(strings = {"만나보세요", "만나 보세요", "특별한 경험", "특별한경험", "혁신적인", "놓치지 마세요",
			"놓치지마세요", "선사합니다", "선사하는", "매력적인", "차원이 다른", "차원이다른", "인생템", "역대급", "고민 끝", "고민끝"})
	void clichesInCardsAndCaption(String term) {
		var issues = StyleRules.check(copy(term, term));
		assertThat(issues).hasSize(2).allMatch(p -> p.ruleLabel().equals("AI 티"));
		assertThat(issues.getFirst().card()).isEqualTo(1);
		assertThat(issues.getLast().slot()).isEqualTo("caption");
	}

	@Test
	void threeInvitationsPassAndFourthWarnsInItsSlot() {
		assertThat(StyleRules.check(copy("담아보세요", "확인해 보세요", "받아보세요"))).isEmpty();
		var issues = StyleRules.check(copy("", "확인해 보세요 오늘", "담아보세요", "받아보세요 지금", "열어 보세요 내일"));
		assertThat(issues).singleElement().matches(p -> p.card() == 4 && p.slot().equals("body"));
		assertThat(StyleRules.check(copy("확인해 보세요 담아보세요 받아보세요 열어보세요")))
				.singleElement().matches(p -> p.card() == 0);
	}

	@Test
	void formalEndingsDoNotWarnButRepeatedCasualWordsDo() {
		assertThat(StyleRules.check(copy("", "면으로 제작했습니다.", "린넨으로 완성했습니다!"))).isEmpty();
		var issues = StyleRules.check(copy("", "면으로 제작했습니다.", "린넨으로 완성했습니다!", "준비했습니다…", "담았습니다?"));
		assertThat(issues).isEmpty();
		assertThat(StyleRules.check(copy("", "매일 들어요.", "가볍게 들어요!", "한 손에 들어요…")))
				.singleElement().matches(p -> p.card() == 3);
	}

	@Test
	void missingBodyOrDifferentEndingBreaksTheRun() {
		assertThat(StyleRules.check(copy("", "제작했습니다", "완성했습니다", "", "준비했습니다"))).isEmpty();
		assertThat(StyleRules.check(copy("", "제작했습니다", "완성했습니다", "면 소재예요", "준비했습니다"))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"공식 높이 14cm", "높이 14cm의 컵", "용량: 350ml", "무게 280 g", "지름 8.5㎝"})
	void specsCopiedFromMaterialWarnOnCardsOnly(String text) {
		var issues = StyleRules.check(copy(text, text));
		assertThat(issues).singleElement().matches(p -> p.card() == 1 && p.ruleLabel().equals("AI 티"));
	}

	@Test
	void threeMeasuresInOneSlotReadAsASpecList() {
		assertThat(StyleRules.check(copy("", "350ml에 280g, 지름은 8cm예요")))
				.singleElement().matches(p -> p.card() == 1 && p.slot().equals("body"));
		assertThat(StyleRules.check(copy("", "손에 쏙 들어오는 14cm", "350ml 넉넉한 한 잔"))).isEmpty();
	}

	@Test
	void cleanCopyAndCoverOptionsAreNotFlagged() {
		var clean = copy(null, "280g의 무게", "이중 잠금 뚜껑");
		assertThat(StyleRules.check(new CopyResult(clean.template(), clean.cards(), clean.caption(), clean.hashtags(),
				List.of(new CoverOption("SCENE", "만나보세요", "혁신적인", List.of()))))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"측면 포켓이 배치된 모습", "상단에 배치된 형태입니다", "제품의 표면과 이음새를 확인하실 수 있습니다", "착용했을 때 드러나는 전체적인 형태입니다", "길이 45cm의 블랙 컬러 백팩 모습입니다.", "색상을 보여줍니다", "사진을 담았습니다"})
	void photoDescriptionsAreQualityProblems(String text) {
		assertThat(CopyQuality.bodyStyle(copy("", text), app.adcheck.support.Samples.brief(TemplateType.PRODUCT_INTRO)))
				.anyMatch(p -> p.ruleLabel().equals("사진 묘사") && p.slot().equals("body"));
	}

	@Test
	void majorityEndingAndExplicitToneApplyOnlyToBodies() {
		var sample = app.adcheck.support.Samples.brief(TemplateType.PRODUCT_INTRO);
		assertThat(CopyQuality.bodyStyle(copy("", "끈을 조여 원하는 핏으로 다듬을 수 있습니다.", "여러 포켓이 수납공간을 늘려줍니다.", "플랩 포켓과 3가지 컬러 구성"), sample))
				.singleElement().matches(p -> p.card() == 3 && p.ruleLabel().equals("말투 혼용"));
		assertThat(CopyQuality.bodyStyle(copy("", "넉넉한 손잡이로 편하게 들어요"), sample)).isEmpty();
		var formal = Samples.createBrief(sample.brandId(), sample.productId(), sample.goal(), sample.template(), sample.keyMessage(), sample.keyFactId(), sample.evidence(), null, "격식 있는 습니다체", List.of());
		assertThat(CopyQuality.bodyStyle(copy("", "편하게 들어요", "핏을 다듬어요", "고를 수 있습니다"), formal))
				.extracting(Problem::card).containsExactly(1, 2);
	}

	private CopyResult copy(String caption, String... bodies) {
		return new CopyResult(TemplateType.PRODUCT_INTRO, IntStream.range(0, bodies.length)
				.mapToObj(i -> new CardCopy(i + 1, CardRole.BENEFIT, null,
						List.of(new SlotCopy("body", bodies[i], List.of(), false)))).toList(), caption, List.of());
	}
}
