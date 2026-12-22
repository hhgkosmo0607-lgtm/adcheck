package app.adcheck.ad.domain.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.support.Samples;

/** 장르·브랜드별 규칙 구성과 기존 문제 순서를 고정한다. */
class ComplianceProfileTest {

	@ParameterizedTest
	@EnumSource(value = Genre.class, names = { "GOODS", "FASHION", "APP", "MUSIC", "PERSON" })
	void generalGenresUseCommonRules(Genre genre) {
		assertGeneral(ComplianceProfile.of(genre, Samples.ctx()));
		assertThat(ComplianceRules.cosmetics(genre, Samples.ctx())).isFalse();
	}

	@Test
	void beautyGenreUsesCosmeticsRules() {
		assertCosmetics(ComplianceProfile.of(Genre.BEAUTY, Samples.ctx()));
		assertThat(ComplianceRules.cosmetics(Genre.BEAUTY, Samples.ctx())).isTrue();
	}

	@ParameterizedTest
	@EnumSource(Genre.class)
	void cosmeticsBrandUsesCosmeticsRulesRegardlessOfGenre(Genre genre) {
		var profile = ComplianceProfile.of(genre, cosmeticsContext());
		if (genre == Genre.FOOD) {
			assertThat(profile.rules()).extracting(Object::getClass).containsExactly(BrandForbiddenTerms.class,
					MedicalTerms.class, CosmeticsRules.class, FoodRules.class, EfficacyClaims.class, Superlatives.class);
		} else assertCosmetics(profile);
		assertThat(ComplianceRules.cosmetics(genre, cosmeticsContext())).isTrue();
	}

	@Test
	void unknownGenreUsesBrandCategory() {
		assertGeneral(ComplianceProfile.of(null, Samples.ctx()));
		assertCosmetics(ComplianceProfile.of(null, cosmeticsContext()));
		assertThat(ComplianceRules.cosmetics(null, Samples.ctx())).isFalse();
		assertThat(ComplianceRules.cosmetics(null, cosmeticsContext())).isTrue();
	}

	@Test
	void mixedCosmeticsAndCommonProblemsKeepTheirOriginalOrder() {
		String text = "스타벅스 치료 습진 재생 약처럼 즉각 의사 추천 주름 천연 항균 최고";
		var sample = Samples.productIntro();
		var card = sample.cards().getFirst();
		var copy = new CopyResult(sample.template(), List.of(
				new CardCopy(4, card.role(), card.photoKind(), List.of(
						new SlotCopy("body", text, List.of(), false),
						new SlotCopy("title", "완치", List.of(), false)))), "치유", List.of("#질병", "#질환"));
		var problems = ComplianceRules.check(copy, Samples.ctx(), Genre.BEAUTY);
		assertThat(problems.subList(0, 11)).extracting(Problem::ruleLabel, Problem::reason).containsExactly(
				tuple("브랜드 금지 표현", "'스타벅스'은(는) 이 브랜드에서 쓰지 않는 표현입니다"),
				tuple("질병 예방·치료 표현", "화장품 광고에는 '치료' 같은 의학적 표현을 쓸 수 없습니다"),
				tuple("질병 예방·치료 표현", "화장품 광고에는 '습진' 같은 질병·의학적 효능 표현을 쓸 수 없습니다"),
				tuple("의약품 오인 표현", "'재생'은(는) 화장품을 의약품으로 오인하게 하는 표현이라 쓸 수 없습니다"),
				tuple("의약품 오인 표현", "화장품을 '약'에 빗대면 의약품으로 오인하게 해서 쓸 수 없습니다"),
				tuple("침투·즉각·절대 효과", "'즉각'처럼 피부 속 침투·즉각 효과·절대적 안전을 말하는 표현은 화장품 광고에 쓸 수 없습니다"),
				tuple("의사·전문가 추천", "화장품 광고에 의사·약사·의료기관·전문가가 추천·보증·사용한다는 표현은 쓸 수 없습니다"),
				tuple("기능성 효능", "'주름'은(는) 기능성 화장품(식약처 심사·보고)만 쓸 수 있습니다. 사실 목록에 기능성 인증이 있을 때 그 내용대로 쓰세요"),
				tuple("근거 없는 효능", "'천연'은(는) 사실 목록에 시험·인증 근거가 있을 때만 쓸 수 있습니다. 사실에 적힌 그대로 쓰세요"),
				tuple("근거 없는 효능", "'항균'은(는) 사실 목록에 그 내용이 있을 때만 쓸 수 있습니다. 사실에 적힌 그대로 쓰세요"),
				tuple("최상급·절대 표현", "'최고'은(는) 사실 목록에 근거가 있을 때만 쓸 수 있습니다"));
		assertThat(problems.subList(0, 11)).allSatisfy(problem -> {
			assertThat(problem.card()).isEqualTo(4);
			assertThat(problem.slot()).isEqualTo("body");
			assertThat(problem.text()).isEqualTo(text);
		});
		assertThat(problems.subList(11, problems.size())).extracting(Problem::card, Problem::slot, Problem::text)
				.containsExactly(tuple(4, "title", "완치"), tuple(0, "caption", "치유"),
						tuple(0, "hashtags", "#질병"), tuple(0, "hashtags", "#질환"));
		assertThat(problems).allSatisfy(problem -> {
			assertThat(problem.kind()).isEqualTo(Problem.Kind.COMPLIANCE);
			assertThat(problem.suggestion()).isNull();
		});
	}

	private static void assertGeneral(ComplianceProfile profile) {
		assertThat(profile.rules()).extracting(Object::getClass).containsExactly(
				BrandForbiddenTerms.class, MedicalTerms.class, EfficacyClaims.class, Superlatives.class);
	}

	private static void assertCosmetics(ComplianceProfile profile) {
		assertThat(profile.rules()).extracting(Object::getClass).containsExactly(
				BrandForbiddenTerms.class, MedicalTerms.class, CosmeticsRules.class, EfficacyClaims.class, Superlatives.class);
	}

	private static AdContext cosmeticsContext() {
		var b = Samples.brand();
		return new AdContext(new AdBrand(b.id(), b.name(), b.target(), b.tone(), AdBrand.Category.COSMETICS,
				b.forbiddenTerms(), b.design()), Samples.product(), Samples.facts(), List.of());
	}

	@Test
	void ordinaryFoodBrandAlsoAppliesFoodRulesWithoutAGenre() {
		var b = Samples.brand();
		var ctx = new AdContext(new AdBrand(b.id(), b.name(), b.target(), b.tone(), AdBrand.Category.FOOD,
				b.forbiddenTerms(), b.design()), Samples.product(), Samples.facts(), List.of());
		assertThat(ComplianceProfile.of(null, ctx).rules()).extracting(Object::getClass).containsExactly(
				BrandForbiddenTerms.class, MedicalTerms.class, FoodRules.class, EfficacyClaims.class, Superlatives.class);
	}
}
