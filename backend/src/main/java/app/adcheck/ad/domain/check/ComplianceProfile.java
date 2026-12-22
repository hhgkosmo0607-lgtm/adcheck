package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.List;

import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;

/** 장르·브랜드 품목 분류에 맞춰 순서 있는 법규 규칙을 고른다. */
record ComplianceProfile(List<ComplianceRule> rules) {
	ComplianceProfile {
		rules = rules == null ? null : List.copyOf(rules);
	}

	static ComplianceProfile of(Genre genre, AdContext ctx) {
		boolean cosmetics = cosmetics(genre, ctx);
		boolean food = food(genre, ctx);
		var rules = new ArrayList<ComplianceRule>();
		rules.add(new BrandForbiddenTerms(ctx.brand().forbiddenTerms()));
		rules.add(new MedicalTerms(cosmetics ? "화장품" : food ? "식품" : "일반 품목"));
		// 브랜드 분류와 장르가 다르면 두 품목의 검사를 모두 유지한다.
		if (cosmetics) rules.add(new CosmeticsRules());
		if (food) rules.add(new FoodRules());
		rules.add(new EfficacyClaims());
		rules.add(new Superlatives());
		return new ComplianceProfile(rules);
	}

	static boolean cosmetics(Genre genre, AdContext ctx) {
		return genre == Genre.BEAUTY || ctx.brand().category() == AdBrand.Category.COSMETICS;
	}

	static boolean food(Genre genre, AdContext ctx) {
		return genre == Genre.FOOD || ctx.brand().category() == AdBrand.Category.FOOD;
	}
}
