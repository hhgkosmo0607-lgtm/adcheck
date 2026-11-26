package app.briefly.ad.domain.check;

import java.util.List;

import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.context.AdBrand;
import app.briefly.ad.domain.context.AdContext;

/** 장르·브랜드 품목 분류에 맞춰 순서 있는 법규 규칙을 고른다. */
record ComplianceProfile(List<ComplianceRule> rules) {
	ComplianceProfile {
		rules = rules == null ? null : List.copyOf(rules);
	}

	static ComplianceProfile of(Genre genre, AdContext ctx) {
		var brand = new BrandForbiddenTerms(ctx.brand().forbiddenTerms());
		if (cosmetics(genre, ctx)) {
			return new ComplianceProfile(List.of(brand, new MedicalTerms("화장품"),
					new CosmeticsRules(), new EfficacyClaims(), new Superlatives()));
		}
		return new ComplianceProfile(List.of(brand, new MedicalTerms("일반 품목"),
				new EfficacyClaims(), new Superlatives()));
	}

	static boolean cosmetics(Genre genre, AdContext ctx) {
		// 새 장르의 법규는 이 선택표에 한 줄과 해당 규칙 클래스를 더한다.
		boolean beauty = switch (genre) {
			case BEAUTY -> true;
			case GOODS, FASHION, APP, MUSIC, PERSON -> false;
			case null -> false;
		};
		return beauty || ctx.brand().category() == AdBrand.Category.COSMETICS;
	}
}
