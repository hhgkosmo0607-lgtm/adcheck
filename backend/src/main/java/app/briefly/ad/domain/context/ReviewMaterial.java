package app.briefly.ad.domain.context;

import java.time.LocalDate;
import java.util.ArrayList;

import app.briefly.ad.domain.AdSubject;
import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.check.Problem;
import java.util.List;
import app.briefly.ad.domain.look.CreativeEvidence;

/** 실제 후기를 현재 제품과 대조하고 광고에 적용한다. */
public record ReviewMaterial(CreativeEvidence.Review evidence) implements CreativeMaterial {
	@Override
	public List<Problem> validate(CopyResult copy, Brief brief) {
		var problems = new ArrayList<>(validate(copy));
		if ((brief.template().supportsExtras() || brief.look().creativeChoice() != null && brief.look().creativeChoice().usesCardFlow()))
			problems.addAll(CreativeMaterial.requiredOn(copy, CardRole.QUOTE, List.of(evidence.quote())));
		return problems;
	}

	@Override
	public AdContext apply(AdContext ctx, AdSubject subject, LocalDate today) {
		var facts = new ArrayList<>(ctx.facts());
		AdProduct product = ctx.product();
		CreativeMaterial.requireSingle(ctx, evidence.productId());
		facts.add(new AdFact(null, "creative_review", "실제 후기 원문: “" + evidence.quote() + "”", "사용자가 광고 사용 가능 여부를 확인한 자료: " + evidence.sourceUrl() + " (외부 검증 안 함)"));
		return new AdContext(ctx.brand(), product, facts, ctx.assets(), ctx.products(), ctx.materials());
	}
}
