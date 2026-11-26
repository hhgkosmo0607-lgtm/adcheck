package app.briefly.ad.domain.check;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.write.CopyNormalizer;

/** 수정 중인 문안과 남은 오류. 오류가 있던 칸의 사본만 받고 새 오류를 만드는 수정은 버린다. */
public record CopyRevision(CopyResult copy, List<Problem> problems) {
	public CopyRevision { problems = List.copyOf(problems); }

	public boolean repairable() {
		return !problems.isEmpty() && problems.stream().allMatch(p ->
				p.card() > 0 && p.card() <= copy.cards().size() && p.slot() != null && copy.cards().get(p.card() - 1).slot(p.slot()) != null
				|| p.card() == 0 && ("caption".equals(p.slot()) || "hashtags".equals(p.slot())));
	}

	public CopyRevision accept(CopyResult proposed, Brief brief, AdContext ctx) {
		if (proposed == null || proposed.cards().size() != copy.cards().size()) return this;
		var current = this;
		for (int n = 0; n < copy.cards().size(); n++) {
			var proposedCard = proposed.cards().get(n);
			for (var slot : copy.cards().get(n).slots()) {
				int number = n + 1;
				if (problems.stream().noneMatch(p -> p.card() == number && Objects.equals(p.slot(), slot.name()))) continue;
				var next = proposedCard.slot(slot.name());
				if (next == null || next.equals(slot)) continue;
				var cards = new ArrayList<>(current.copy().cards());
				var old = cards.get(n);
				cards.set(n, old.withSlot(next));
				current = current.acceptOne(current.copy().withCards(cards), brief, ctx);
			}
		}
		if (problems.stream().anyMatch(p -> p.card() == 0 && "caption".equals(p.slot())))
			current = current.acceptOne(current.copy().withCaption(proposed.caption()), brief, ctx);
		if (problems.stream().anyMatch(p -> p.card() == 0 && "hashtags".equals(p.slot())))
			current = current.acceptOne(current.copy().withHashtags(proposed.hashtags()), brief, ctx);
		return current;
	}

	private CopyRevision acceptOne(CopyResult candidate, Brief brief, AdContext ctx) {
		candidate = CopyNormalizer.normalize(candidate, brief, ctx);
		var after = CopyValidator.validate(candidate, brief, ctx);
		// 다른 칸이나 핵심 메시지에 새 문제가 생기면 이 수정 한 개만 버린다.
		boolean newProblem = after.stream().anyMatch(p -> problems.stream().noneMatch(old ->
				old.card() == p.card() && Objects.equals(old.slot(), p.slot()) && old.rule() == p.rule()));
		return newProblem ? this : new CopyRevision(candidate, after);
	}
}
