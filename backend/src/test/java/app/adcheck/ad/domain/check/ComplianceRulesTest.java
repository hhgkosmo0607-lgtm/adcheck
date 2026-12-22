package app.adcheck.ad.domain.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.support.Samples;

/** A 확인: 금지 표현을 일부러 넣은 테스트 카피를 전부 잡아낸다. */
class ComplianceRulesTest {

	@Test
	void cleanSamplePasses() {
		assertThat(ComplianceRules.check(Samples.productIntro(), Samples.ctx())).isEmpty();
		assertThat(ComplianceRules.check(Samples.info(), Samples.ctx())).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"국내 최고의 보온력", "판매 1위 텀블러", "업계 유일의 이중 잠금", "완벽한 보온", "100% 만족 보장",
			"무조건 따뜻해요", "평생 쓰는 텀블러", "기적의 보온력", "No.1 텀블러", "세계 최초 기술",
			"냉증 치료에 도움", "면역력을 높여요", "염증 완화", "혈액순환·혈압 관리", "부작용 없는 소재",
			"스타벅스보다 오래가요",
			"물세탁으로 위생적으로 관리해요", "항균 소재라 안심", "피부에 안전한 소재", "친환경 텀블러" })
	void forbiddenExpressionsAreCaught(String sentence) {
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", sentence, List.of("fact_01"), false));
		List<Problem> problems = ComplianceRules.check(copy, Samples.ctx());
		assertThat(problems).as(sentence).isNotEmpty();
		assertThat(problems).allMatch(p -> p.kind() == Problem.Kind.COMPLIANCE && p.card() == 4);
	}

	@Test
	void forbiddenExpressionInCaptionOrHashtagIsCaught() {
		var c = Samples.productIntro();
		assertThat(ComplianceRules.check(new CopyResult(c.template(), c.cards(), "최고의 텀블러", c.hashtags()), Samples.ctx()))
				.extracting(Problem::slot).containsExactly("caption");
		assertThat(ComplianceRules.check(new CopyResult(c.template(), c.cards(), c.caption(), List.of("#완치")), Samples.ctx()))
				.extracting(Problem::slot).containsExactly("hashtags");
	}

	@Test
	void superlativeBackedByFactIsAllowed() {
		var facts = new java.util.ArrayList<>(Samples.facts());
		facts.add(new AdFact(java.util.UUID.randomUUID(), "fact_05", "2025 텀블러 카테고리 판매 1위", "쿠팡 2025 연간 랭킹"));
		var ctx = new AdContext(Samples.brand(), Samples.product(), facts, List.of());
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", "2025 판매 1위 텀블러", List.of("fact_05"), false));
		assertThat(ComplianceRules.check(copy, ctx)).isEmpty();
		// 근거 사실을 달지 않으면 걸린다
		var noRef = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", "2025 판매 1위 텀블러", List.of("fact_01"), false));
		assertThat(ComplianceRules.check(noRef, ctx)).isNotEmpty();
	}

	/** 실제 광고에서 발견: "물세탁 가능"을 "위생적"으로 넓혀 썼다. 효능 단어는 사실에 그 말이 있을 때만. */
	@Test
	void efficacyWordNeedsAFactThatSaysIt() {
		var facts = new java.util.ArrayList<>(Samples.facts());
		facts.add(new AdFact(java.util.UUID.randomUUID(), "fact_05", "항균 원단 사용", "KOTITI 항균 시험 성적서"));
		var ctx = new AdContext(Samples.brand(), Samples.product(), facts, List.of());
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", "항균 원단이라 매일 써도 산뜻해요", List.of("fact_05"), false));
		assertThat(ComplianceRules.check(copy, ctx)).isEmpty();
		var stretched = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", "항균 원단이라 위생적이에요", List.of("fact_05"), false));
		assertThat(ComplianceRules.check(stretched, ctx)).extracting(Problem::ruleLabel).containsExactly("근거 없는 효능");
	}

	/** 실행 중 발견: 제목 칸은 사실 번호를 달지 않으므로, 사실을 그대로 옮긴 제목이 걸리면 안 된다. */
	@Test
	void titleRepeatingAnEvidencedFactIsAllowedButOutOfContextIsNot() {
		var facts = new java.util.ArrayList<>(Samples.facts());
		facts.add(new AdFact(java.util.UUID.randomUUID(), "fact_05", "린넨 100%", "원단 시험성적서"));
		var ctx = new AdContext(Samples.brand(), Samples.product(), facts, List.of());

		var title = CopyValidatorTest.replaceSlot(1, new SlotCopy("title", "린넨 100% 앞치마", List.of(), false));
		assertThat(ComplianceRules.check(title, ctx)).isEmpty();

		// 같은 '100%'라도 사실과 다른 맥락이면 걸린다
		var outOfContext = CopyValidatorTest.replaceSlot(1, new SlotCopy("title", "만족도 100% 앞치마", List.of(), false));
		assertThat(ComplianceRules.check(outOfContext, ctx)).extracting(Problem::ruleLabel).containsExactly("최상급·절대 표현");

		// 근거 없는 사실이면 같은 문장이어도 걸린다
		var unproven = new AdContext(Samples.brand(), Samples.product(), List.of(
				new AdFact(java.util.UUID.randomUUID(), "fact_01", "린넨 100%", null)), List.of());
		assertThat(ComplianceRules.check(title, unproven)).isNotEmpty();
	}

	/** 실행 중 발견: 금지 표현이 제품 이름과 겹치면 제품 이름을 쓸 때마다 걸려 광고를 만들 수 없었다. */
	@Test
	void forbiddenTermInsideProductNameIsIgnoredButElsewhereIsCaught() {
		var brand = new app.adcheck.ad.domain.context.AdBrand(Samples.BRAND_ID, "무신사", null, null, app.adcheck.ad.domain.context.AdBrand.Category.GENERAL,
				List.of("니트"), null);
		var product = new app.adcheck.ad.domain.context.AdProduct(Samples.PRODUCT_ID, Samples.BRAND_ID, "무신사 니트", null, null);
		var ctx = new AdContext(brand, product, Samples.facts(), List.of());
		var named = CopyValidatorTest.replaceSlot(1, new SlotCopy("title", "무신사 니트 출시", List.of(), false));
		assertThat(ComplianceRules.check(named, ctx)).isEmpty();
		var elsewhere = CopyValidatorTest.replaceSlot(1, new SlotCopy("title", "포근한 니트 한 벌", List.of(), false));
		assertThat(ComplianceRules.check(elsewhere, ctx)).extracting(Problem::ruleLabel).containsExactly("브랜드 금지 표현");
	}

	/** 화장품 장르 광고. 사실: 수분 크림, 미백 기능성 인증, 자극 시험 결과. */
	static AdContext beautyCtx() {
		var product = new app.adcheck.ad.domain.context.AdProduct(Samples.PRODUCT_ID, Samples.BRAND_ID, "온기로 수분 크림 50ml", "32,000원", null);
		return new AdContext(Samples.brand(), product, List.of(
				new AdFact(java.util.UUID.randomUUID(), "fact_01", "히알루론산 5종 함유", "전성분표"),
				new AdFact(java.util.UUID.randomUUID(), "fact_02", "미백 기능성 화장품 (식약처 보고)", "기능성화장품 보고서"),
				new AdFact(java.util.UUID.randomUUID(), "fact_03", "피부과 전문의 자극 테스트 완료", "OO피부연구소 인체적용시험 결과서"),
				new AdFact(java.util.UUID.randomUUID(), "fact_04", "주름 개선에 도움", null)), List.of());
	}

	static List<Problem> checkBeauty(String sentence) {
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", sentence, List.of(), false));
		return ComplianceRules.check(copy, beautyCtx(), Genre.BEAUTY);
	}

	/** 화장품법 표시·광고 기준: 기능성·질병·의약품 오인·전문가 추천·침투·즉각·절대 표현을 전부 잡는다. */
	@ParameterizedTest
	@ValueSource(strings = {
			// 기능성 인증 없는 기능성 효능 (사실의 미백 기능성은 미백만 허용)
			"주름 개선 크림", "잔주름이 펴지는 크림", "SPF50+ 자외선 차단", "기미·주근깨 케어", "탈모 고민 끝", "여드름 피부에 딱",
			"화이트닝 크림", "튼살 케어",
			// 질병 치료·예방
			"여드름 치료", "아토피 개선", "피부염 완화", "홍조를 잡아요", "가려움 진정", "상처 회복 크림", "흉터 케어",
			"항염 성분", "발모 효과", "디톡스 크림", "노화 방지 크림",
			// 의약품 오인
			"바르는 약", "약처럼 바르세요", "피부 약 같은 크림", "처방받은 듯한 효과", "피부 재생 크림", "세포까지 채워요",
			"줄기세포 앰플", "DNA 회복",
			// 의사·전문가 추천
			"피부과 의사 추천", "전문가가 추천하는 크림", "약사가 만든 크림", "병원에서 쓰는 크림", "피부과 전문의가 선택한 크림",
			// 최고·유일 같은 절대 표현
			"최고의 수분 크림", "유일한 크림", "완벽한 보습", "100% 흡수",
			// 피부 속 침투·즉각 효과·절대 안전
			"피부 속까지 침투", "진피층까지 전달", "피부 깊숙이 스며들어요", "즉각 효과", "단번에 촉촉", "하룻밤 만에 달라져요",
			"무자극 크림", "자극 없는 크림", "부작용 걱정 없어요",
			// 근거 없는 효능 (시험·인증 근거가 사실 목록에 없음)
			"피부 진정 크림", "천연 크림", "항산화 크림", "피부 장벽 강화" })
	void cosmeticsForbiddenExpressionsAreCaught(String sentence) {
		List<Problem> problems = checkBeauty(sentence);
		assertThat(problems).as(sentence).isNotEmpty();
		assertThat(problems).allMatch(p -> p.kind() == Problem.Kind.COMPLIANCE && p.card() == 4);
	}

	/** 제형·발색·향·사용감, 근거 있는 기능성·시험 결과, '약'이 들어도 약이 아닌 말(약산성·약 2주)은 통과한다. */
	@ParameterizedTest
	@ValueSource(strings = {
			"촉촉하게 마무리되는 크림", "가볍게 발리는 젤 텍스처", "은은한 향", "끈적임 없이 산뜻해요", "히알루론산 5종 수분감",
			"약산성 클렌저", "약 2주 사용 후기", "약 한 달 쓰는 양", "약간 묽은 제형", "한정 수량 예약 판매",
			"미백 기능성 크림", "피부과 전문의 자극 테스트 완료", "자극을 피하고 싶은 날", "#수분크림" })
	void cosmeticsAllowedExpressionsPass(String sentence) {
		assertThat(checkBeauty(sentence)).as(sentence).isEmpty();
	}

	/** 근거 없는 사실(fact_04 '주름 개선에 도움')이나 기능성이라는 말이 없는 사실로는 기능성 효능을 쓸 수 없다. */
	@Test
	void functionalClaimNeedsAnEvidencedFunctionalFact() {
		assertThat(checkBeauty("미백 기능성 크림")).isEmpty();
		assertThat(checkBeauty("주름 개선에 도움")).extracting(Problem::ruleLabel).contains("기능성 효능");
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", "미백 기능성 크림", List.of("fact_01"), false));
		assertThat(ComplianceRules.check(copy, beautyCtx(), Genre.BEAUTY)).extracting(Problem::ruleLabel).contains("기능성 효능");
	}

	/** 화장품 기준은 화장품 장르(또는 브랜드 분류가 화장품)에서만 적용한다. 다른 장르의 '재생'(재생 플라스틱 등)은 잡지 않는다. */
	@Test
	void cosmeticsRulesApplyOnlyToBeauty() {
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", "재생 플라스틱 뚜껑", List.of("fact_01"), false));
		assertThat(ComplianceRules.check(copy, Samples.ctx(), Genre.GOODS)).isEmpty();
		assertThat(ComplianceRules.check(copy, Samples.ctx(), Genre.BEAUTY)).extracting(Problem::ruleLabel).contains("의약품 오인 표현");
		var b = Samples.brand();
		var cosmeticsBrand = new AdContext(new app.adcheck.ad.domain.context.AdBrand(b.id(), b.name(), b.target(), b.tone(),
				app.adcheck.ad.domain.context.AdBrand.Category.COSMETICS, b.forbiddenTerms(), b.design()), Samples.product(), Samples.facts(), List.of());
		assertThat(ComplianceRules.check(copy, cosmeticsBrand)).isNotEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"질병 예방", "감기 치료", "면역력 강화", "혈당 개선", "다이어트 효과", "살 빠지는 차", "살이빠지는 간식",
			"살이 빠져요", "체지방 감소", "체중감량", "건강기능식품", "약처럼 먹는 차"})
	void ordinaryFoodRejectsMedicalAndFunctionalClaims(String claim) {
		var copy = CopyValidatorTest.replaceSlot(4, new SlotCopy("body", claim, List.of("fact_01"), false));
		assertThat(ComplianceRules.check(copy, Samples.ctx(), Genre.FOOD)).singleElement().satisfies(problem -> {
			assertThat(problem.text()).isEqualTo(claim);
			assertThat(problem.kind()).isEqualTo(Problem.Kind.COMPLIANCE);
		});
	}

	@Test
	void foodChecksCaptionsAndHashtagsWithoutBlockingOrdinaryCookingInstructions() {
		var c = Samples.productIntro();
		var copy = new CopyResult(c.template(), c.cards(), "다이어트 효과", List.of("#살빠지는"));
		assertThat(ComplianceRules.check(copy, Samples.ctx(), Genre.FOOD)).extracting(Problem::slot).containsExactly("caption", "hashtags");
		assertThat(ComplianceRules.check(copy, Samples.ctx(), Genre.GOODS)).isEmpty();
		var safe = new CopyResult(c.template(), c.cards(), "약 3분간 우려 드세요", List.of("#보리차"));
		assertThat(ComplianceRules.check(safe, Samples.ctx(), Genre.FOOD)).isEmpty();
	}
}
