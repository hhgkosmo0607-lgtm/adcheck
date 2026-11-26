package app.briefly.ad.domain.context;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import app.briefly.ad.domain.AdSubject;
import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.check.CopyRule;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.look.CreativeEvidence;
import app.briefly.shared.domain.error.BadRequestException;

/** 비교 특징을 현재 제품과 대조하고 광고에 적용한다. */
public record ComparisonMaterial(CreativeEvidence.Comparison evidence) implements CreativeMaterial {
	@Override
	public List<Problem> validate(CopyResult copy, Brief brief) {
		if (!brief.look().creativeChoice().usesCardFlow()) return validate(copy);
		var problems = new ArrayList<>(CreativeMaterial.super.validate(copy));
		problems.addAll(CreativeMaterial.requiredOn(copy, CardRole.CRITERION, List.of(evidence.criterion(), evidence.unit())));
		for (var item : evidence.items()) {
			int owner = brief.subject().productIds().indexOf(item.productId());
			var card = copy.cards().stream().filter(c -> c.role() == CardRole.COMPARE &&
					brief.subject().productIndex(c.index(), copy.cards().size()) == owner).findFirst().orElse(null);
			if (card == null) problems.add(Problem.format(0, null, CopyRule.COMPARISON_CARD, "제품마다 비교 카드가 필요해요"));
			else if (card.slots().stream().noneMatch(s -> s.factIds().contains(item.factId())))
				problems.add(Problem.format(card.index(), "body", CopyRule.MISSING_COMPARISON, "이 제품의 비교 사실 번호를 넣어주세요: " + item.factId(), item.factId()));
		}
		return problems;
	}

	@Override
	public AdContext apply(AdContext ctx, AdSubject subject, LocalDate today) {
		if (evidence.checkedOn().isAfter(today) || ctx.products().size() != evidence.items().size() || ctx.products().size() < 2)
			throw new BadRequestException("기준일은 오늘까지, 비교 특징은 고른 제품마다 하나씩 골라주세요");
		var seen = new HashSet<UUID>();
		for (var item : evidence.items()) {
			int i = -1;
			for (int n = 0; n < ctx.products().size(); n++) if (ctx.products().get(n).id().equals(item.productId())) i = n;
			if (i < 0 || !seen.add(item.productId()) || subject == null || !item.factId().startsWith(subject.prefix(i)) ||
					ctx.fact(item.factId()).filter(AdFact::hasEvidence).isEmpty())
				throw new BadRequestException("비교 특징의 제품·사실 번호·근거를 다시 확인해주세요");
		}
		return ctx;
	}

	@Override
	public List<Problem> validate(CopyResult copy) {
		var problems = new ArrayList<>(CreativeMaterial.super.validate(copy));
		var used = copy.cards().stream().flatMap(c -> c.slots().stream()).flatMap(s -> s.factIds().stream()).collect(Collectors.toSet());
		for (var item : evidence.items()) if (!used.contains(item.factId()))
			problems.add(Problem.format(0, null, CopyRule.MISSING_COMPARISON, "비교할 특징 번호를 사용해주세요: " + item.factId()));
		return problems;
	}
}
