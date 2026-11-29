package app.adcheck.ad.domain.write;

import java.util.ArrayList;
import java.util.List;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdContext;

/** 사진 구성의 표지는 카탈로그 이름으로 채우고, 나머지는 글 없는 카드로 만든다. */
public final class CatalogCardCopy {
	private CatalogCardCopy() {}

	public static CopyResult fill(CopyResult copy, Brief brief, AdContext ctx) {
		if (brief.template().writesCardCopy()) return copy;
		var cards = new ArrayList<CardCopy>();
		for (var spec : brief.specs()) {
			var slots = cards.isEmpty() ? List.of(
					new SlotCopy("title", clipped(ctx.product().name(), spec.slot("title").maxLength()), List.of(), false),
					new SlotCopy("subtitle", clipped(ctx.brand().name(), spec.slot("subtitle").maxLength()), List.of(), false))
					: List.<SlotCopy>of();
			cards.add(new CardCopy(cards.size() + 1, spec.role(), spec.photoKind(), slots));
		}
		return new CopyResult(brief.template(), cards, copy.caption(), copy.hashtags(), List.of(), brief.subject());
	}

	/** 그리기 시험이 불가능한 환경에서도 상한을 넘는 이름 때문에 제작이 막히지 않게 한다. */
	private static String clipped(String text, int max) {
		return text.codePointCount(0, text.length()) <= max ? text : text.substring(0, text.offsetByCodePoints(0, max));
	}
}
