package app.adcheck.ad.domain.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import app.adcheck.ad.domain.CardCount;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.write.CopyNormalizer;
import app.adcheck.support.Samples;

class CopyRelaxTest {
	private static final List<String> RULES = List.of("브랜드 정보에 없는 사실", "근거 없는 효능", "거짓·과장");

	private static Problem issue(String text, String rule) {
		return Problem.compliance( 4, "body", text, rule, "근거 확인", null);
	}

	@ParameterizedTest
	@ValueSource(strings = {"꾸미지 않은 듯 자연스럽게", "출근길에 툭 걸치기 좋은 코트예요", "편하게 들기 좋은 손잡이", "고급스러운 느낌의 레더", "어디에나 무난하게 어울리는 블랙"})
	void ordinaryExpressionsPass(String text) {
		var issues = RULES.stream().map(rule -> issue(text, rule)).toList();
		assertThat(ReviewIssues.select(issues, Samples.productIntro(), Samples.ctx(), Genre.FASHION)).isEmpty();
		assertThat(ComplianceRules.check(new CopyResult(TemplateType.PRODUCT_INTRO, List.of(), text, List.of()), Samples.ctx())).isEmpty();
		assertThat(CopyValidator.validate(CopyValidatorTest.replaceSlot(5, new SlotCopy("body", text, List.of(), false)),
				Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx())).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"피부에 순한 린넨", "위생적으로 관리", "업계 1위", "100% 방수", "5분 만에 완성", "흡수율 2배", "인증 받은 소재", "특허 기술"})
	void concreteClaimsStillNeedReview(String text) {
		var issues = RULES.stream().map(rule -> issue(text, rule)).toList();
		assertThat(ReviewIssues.select(issues, Samples.productIntro(), Samples.ctx(), Genre.GOODS)).hasSize(3);
		assertThat(CopyValidator.validate(CopyValidatorTest.replaceSlot(5, new SlotCopy("body", text, List.of(), false)),
				Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx())).anyMatch(p -> p.ruleLabel().equals("근거 번호"));
	}

	@Test
	void specificFactMismatchAndNumericReasonRemainEvenForShortQuotes() {
		for (String reason : List.of("면으로 등록했는데 울 소재로 썼어요", "수치가 등록한 사실과 달라요")) {
			var issue = Problem.compliance( 4, "body", "짧은 인용", "브랜드 정보에 없는 사실", reason, null);
			assertThat(ReviewIssues.select(List.of(issue), Samples.productIntro(), Samples.ctx(), Genre.GOODS)).containsExactly(issue);
		}
	}

	@Test
	void cosmeticsAndOtherRulesKeepTheirReview() {
		for (String text : List.of("주름 개선", "여드름 완화", "고급스러운 느낌")) {
			var issues = List.of(issue(text, "근거 없는 효능"));
			assertThat(ReviewIssues.select(issues, Samples.productIntro(), Samples.ctx(), Genre.BEAUTY)).hasSize(1);
			var b = Samples.brand();
			var ctx = new AdContext(new AdBrand(b.id(), b.name(), b.target(), b.tone(), AdBrand.Category.COSMETICS, b.forbiddenTerms(), b.design()), Samples.product(), Samples.facts(), List.of());
			assertThat(ReviewIssues.select(issues, Samples.productIntro(), ctx, Genre.GOODS)).hasSize(1);
		}
		assertThat(ReviewIssues.select(List.of(issue("차분한 분위기", "브랜드 금지 표현")), Samples.productIntro(), Samples.ctx(), Genre.GOODS)).hasSize(1);
	}

	@Test
	void missingIdsAreFilledWithMostOverlappingFactAndUnknownIdsAreRemoved() {
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		var ctx = new AdContext(Samples.brand(), Samples.product(), List.of(
				new AdFact(UUID.randomUUID(), "fact_01", "넉넉한 손잡이", "설명서"),
				new AdFact(UUID.randomUUID(), "fact_02", "손잡이", "설명서")), List.of());
		var copy = CopyValidatorTest.replaceSlot(5, new SlotCopy("body", "넉넉한 손잡이로 편하게 들어요", List.of(), false));
		var result = CopyNormalizer.normalize(copy, brief, ctx);
		assertThat(result.cards().get(4).slot("body").factIds()).containsExactly("fact_01");
		copy = CopyValidatorTest.replaceSlot(5, new SlotCopy("body", "꾸미지 않은 듯 자연스럽게", List.of("fact_99"), false));
		result = CopyNormalizer.normalize(copy, brief, ctx);
		assertThat(result.cards().get(4).slot("body").factIds()).isEmpty();
		assertThat(result.cards().get(4).text("body")).isEqualTo("꾸미지 않은 듯 자연스럽게");
	}

	@Test
	void keyFactWordsCountWithoutId() {
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", "12시간 보온으로 따뜻해요", List.of(), false));
		assertThat(CopyValidator.validate(copy, Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx()))
				.noneMatch(p -> p.ruleLabel().equals("핵심 메시지"));
	}

	@Test
	void unsupportedNumberGetsNoReferenceAndFails() {
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		var copy = CopyNormalizer.normalize(CopyValidatorTest.replaceSlot(5, new SlotCopy("body", "흡수율 2배", List.of(), false)), brief, Samples.ctx());
		assertThat(copy.cards().get(4).slot("body").factIds()).isEmpty();
		assertThat(CopyValidator.validate(copy, brief, Samples.ctx())).anyMatch(p -> p.ruleLabel().equals("근거 번호"));
	}

	@Test
	void styleNoticeDoesNotRequirePublishingCheckButComplianceDoes() {
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		var copy = CopyValidatorTest.replaceSlot(8, new SlotCopy("body", "제품 안내입니다", List.of(), false));
		var notices = CopyQuality.qualityNotices(copy, brief, Samples.ctx());
		assertThat(notices).isNotEmpty().allMatch(n -> n.kind() == CopyNotice.Kind.STYLE);
		assertThat(content(copy, notices).needsCheck()).isFalse();
		assertThat(content(copy, List.of(new CopyNotice(CopyNotice.Kind.CHECK, 1, "title", "문장", "법규 확인"))).needsCheck()).isTrue();
	}

	private static Content content(CopyResult copy, List<CopyNotice> notices) {
		return new Content(null, null, 1, null, copy, List.of(), true, List.of(), null, null, Content.Origin.GENERATE, null, null, null, notices);
	}

	@ParameterizedTest
	@ValueSource(strings = {"온기로, 프로필 링크에서 만나 보세요", "원하는 색상을 확인해 보세요", "링크에서 골라 보세요", "원하는 색상을 확인하세요", "다른 제품도 둘러봐요", "원하는 색을 고르세요", "여기서 만나세요", "프로필에서 구매해 주세요", "한번 보세요"})
	void purchaseInvitationsPass(String text) {
		var copy = CopyValidatorTest.replaceSlot(8, new SlotCopy("body", text, List.of(), false));
		assertThat(CopyQuality.repetitions(copy, null)).noneMatch(p -> p.ruleLabel().equals("구매 행동"));
	}


	@ParameterizedTest
	@ValueSource(strings = {"프로필 링크에서 백팩을 확인합니다.", "원하는 색상을 확인할 수 있습니다.",
			"제품을 구매했습니다.", "확인해 보세요. 여기에서 구매할 수 있습니다."})
	void descriptivePurchaseEndingsNeedRevision(String text) {
		var copy = CopyValidatorTest.replaceSlot(8, new SlotCopy("body", text, List.of(), false));
		assertThat(CopyQuality.repetitions(copy, null)).anyMatch(p -> p.ruleLabel().equals("구매 행동"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"가볍게 걸치기 좋은 형태예요", "차분한 감성을 담았습니다"})
	void subjectiveBodyIsNotPhotoDescription(String text) {
		var copy = CopyValidatorTest.replaceSlot(5, new SlotCopy("body", text, List.of(), false));
		assertThat(CopyQuality.bodyStyle(copy, Samples.brief(TemplateType.PRODUCT_INTRO))).noneMatch(p -> p.ruleLabel().equals("사진 묘사"));
	}

	@Test
	void infoCardsAreNotLimitedByProductFacts() {
		assertThat(CardCount.forProduct(TemplateType.INFO, 7, 1, 0).value()).isEqualTo(7);
		assertThat(CardCount.forProduct(TemplateType.PRODUCT_INTRO, 8, 1, 0).value()).isEqualTo(3);
	}
}
