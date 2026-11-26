package app.briefly.ad.domain.context;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import app.briefly.ad.domain.AdSubject;
import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.look.CreativeEvidence;
import app.briefly.shared.domain.error.BadRequestException;

/** 혜택 조건을 현재 제품과 대조하고 광고에 적용한다. */
public record OfferMaterial(CreativeEvidence.Offer evidence, boolean cardFlow) implements CreativeMaterial {
	@Override
	public List<String> requiredText() { return evidence.requiredText(cardFlow); }

	@Override
	public List<Problem> validate(CopyResult copy, Brief brief) {
		var problems = new ArrayList<>(validate(copy));
		if ((brief.template().supportsExtras() || brief.look().creativeChoice() != null && brief.look().creativeChoice().usesCardFlow()))
			problems.addAll(CreativeMaterial.requiredOn(copy, CardRole.TERMS, requiredText().subList(0, brief.template().requiredOfferTexts())));
		return problems;
	}

	@Override
	public AdContext apply(AdContext ctx, AdSubject subject, LocalDate today) {
		var facts = new ArrayList<>(ctx.facts());
		AdProduct product = ctx.product();
		CreativeMaterial.requireSingle(ctx, evidence.productId());
		facts.add(new AdFact(null, "creative_offer", String.join(" / ", requiredText()), "사용자가 확인한 판매 조건: " + evidence.sourceUrl() + " (외부 검증 안 함)"));
		// 구매 안내 상자도 이번 광고의 혜택가를 쓴다. 저장된 정상 가격과 충돌하지 않게 한다.
		product = product.withPrice(evidence.salePrice() + "원").withSalesUrl(evidence.salesUrl());
		return new AdContext(ctx.brand(), product, facts, ctx.assets(), List.of(product), ctx.materials());
	}

	@Override
	public void checkForNew(LocalDate today) {
		if (evidence.endedBy(today)) throw new BadRequestException("이미 끝난 혜택이에요. 기간을 다시 확인해주세요");
	}
}
