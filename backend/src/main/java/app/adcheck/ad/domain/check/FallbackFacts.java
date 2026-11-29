package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.Set;
import java.util.HashSet;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.MixedFlow;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;

/** 카드의 제품 소속·근거·다른 카드 사용 여부로 사실을 고른다. */
record FallbackFacts(CopyResult copy, Brief brief, AdContext ctx) {
	/** 정해 둔 사실 → 이 카드가 이미 쓴 사실 → 다른 카드가 쓰지 않은 사실 → 근거 있는 아무 사실 순서로 고른다 */
	String choose(int card, String preferred, boolean fresh) {
		var candidates = new ArrayList<String>();
		if (preferred != null) candidates.add(preferred);
		var assigned = new MixedFlow(brief).featureFacts().get(card);
		if (assigned != null) candidates.add(assigned);
		if (!fresh) copy.cards().get(card - 1).slots().forEach(s -> candidates.addAll(s.factIds()));
		Set<String> used = new HashSet<>();
		copy.cards().stream().filter(c -> c.index() != card).forEach(c -> c.slots().forEach(s -> used.addAll(s.factIds())));
		var product = ctx.facts().stream().map(AdFact::code).filter(id -> !id.startsWith("creative_")).toList();
		product.stream().filter(id -> !used.contains(id)).forEach(candidates::add);
		if (!fresh) candidates.addAll(product);
		return candidates.stream().filter(id -> allowed(id, card, true)).findFirst().orElse(null);
	}

	/** 이 카드에 쓸 수 있는 사실 번호인지: 목록에 있고, 장점 문장이면 근거가 있고, 여러 제품 광고면 그 카드 제품의 사실 */
	boolean allowed(String id, int card, boolean claim) {
		var fact = ctx.fact(id);
		if (fact.isEmpty() || claim && !fact.get().hasEvidence()) return false;
		AdSubject subject = brief.subject();
		if (subject != null && (subject.grouped() || subject.mode() == AdSubject.Mode.TOPIC)) {
			int owner = subject.productIndex(card, brief.specs().size());
			if (owner >= 0 && !id.startsWith(subject.prefix(owner))) return false;
		}
		return true;
	}

}
