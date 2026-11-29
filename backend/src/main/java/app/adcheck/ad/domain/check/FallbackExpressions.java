package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.List;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdContext;

/** 지적된 표현을 문장 단위로 빼고 남은 문장을 법규 규칙으로 확인한다. */
record FallbackExpressions(CopyResult copy, Brief brief, AdContext ctx) {
	/**
	 * 지적된 문장과 규칙에 걸리는 문장을 뺀 나머지. 지적 문장이 칸 전체이면 규칙에 걸리는 문장만 빼고,
	 * 어느 문장도 찾지 못하면 (AI가 바꿔 말해 지적한 경우) 칸 전체를 뺀다.
	 */
	String withoutFlagged(String text, String flagged, int card, String slot, List<String> factIds) {
		if (text == null) return "";
		var sentences = text.strip().split("(?<=[.!?。])\\s+|\\n+");
		boolean whole = flagged == null || bare(flagged).equals(bare(text));
		var kept = new ArrayList<String>();
		int count = 0;
		for (String s : sentences) {
			if (s.isBlank()) continue;
			count++;
			boolean hit = !whole && mentions(s, flagged);
			if (!hit && clean(s, card, slot, factIds)) kept.add(s.strip());
		}
		if (kept.size() == count) return "";
		return String.join(card == 0 ? "\n" : " ", kept);
	}

	/** 이 글 하나만 놓고 규칙 검수를 돌렸을 때 문제가 없는지 */
	boolean clean(String text, int card, String slot, List<String> factIds) {
		CopyResult one;
		if (card == 0 && "caption".equals(slot)) one = new CopyResult(copy.template(), List.of(), text, List.of());
		else if (card == 0) one = new CopyResult(copy.template(), List.of(), null, List.of(text));
		else {
			var c = copy.cards().get(card - 1);
			one = new CopyResult(copy.template(), List.of(new CardCopy(card, c.role(), c.photoKind(),
					List.of(new SlotCopy(slot, text, factIds, false)))), null, List.of());
		}
		return ComplianceRules.check(one, ctx, brief.genre()).isEmpty();
	}

	static boolean mentions(String text, String flagged) {
		return text != null && flagged != null && !bare(flagged).isEmpty()
				&& (bare(text).contains(bare(flagged)) || bare(text).contains(bare(flagged).replace("#", "")));
	}

	private static String bare(String s) {
		return s == null ? "" : s.replaceAll("[\\s\"'“”‘’]", "");
	}

}
