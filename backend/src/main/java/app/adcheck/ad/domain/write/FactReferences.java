package app.adcheck.ad.domain.write;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;

/** 문장과 사실의 낱말 겹침으로 빠진 번호를 보완한다. 문장 내용은 바꾸지 않는다. */
public final class FactReferences {
	private FactReferences() {}

	public static int overlap(String text, AdFact fact) {
		if (text == null || fact == null) return 0;
		String compact = text.toLowerCase(Locale.ROOT).replaceAll("\\s", "");
		return (int) Arrays.stream(fact.content().toLowerCase(Locale.ROOT).split("[^가-힣a-z0-9]+"))
				.map(w -> w.replaceFirst("(?:으로|에서|에는|의|을|를|이|가|은|는|에|와|과|로)$", ""))
				.filter(w -> w.length() >= 2 && !w.matches("가능|사용|제품|구성|있음"))
				.distinct().filter(compact::contains).count();
	}

	public static SlotCopy normalize(SlotCopy slot, Brief brief, AdContext ctx, int card, boolean claim) {
		List<String> ids = slot.factIds().stream().filter(id -> ctx.fact(id).isPresent()).toList();
		if (claim && ids.isEmpty() && !slot.generalKnowledge()) {
			int owner = brief.subject() == null ? -1 : brief.subject().productIndex(card, brief.specs().size());
			ids = ctx.facts().stream().filter(AdFact::hasEvidence)
					.filter(f -> owner < 0 || f.code().startsWith(brief.subject().prefix(owner)))
					.filter(f -> overlap(slot.text(), f) > 0)
					.max(Comparator.comparingInt(f -> overlap(slot.text(), f)))
					.map(f -> List.of(f.code())).orElse(List.of());
		}
		return new SlotCopy(slot.name(), slot.text(), ids, slot.generalKnowledge());
	}
}
