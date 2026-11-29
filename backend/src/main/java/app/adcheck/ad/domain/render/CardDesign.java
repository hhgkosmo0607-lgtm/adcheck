package app.adcheck.ad.domain.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * AI가 광고 한 편을 위해 짠 카드 디자인. 글자는 들어 있지 않다: 문장 자리(data-slot)·채울 자리(data-fill)만 있고,
 * 렌더러가 검수를 통과한 문장을 그대로 채운다 (AI가 쓴 글자가 광고에 들어가지 않게).
 *
 * @param concept 디자인 방향 한 문장 (기록용)
 * @param css     모든 카드에 함께 쓰는 CSS (한 세트로 보이게)
 * @param cards   카드별 HTML (body 안쪽)
 */
public record CardDesign(String concept, String css, List<Card> cards) {

	public CardDesign {
		cards = cards == null ? List.of() : List.copyOf(cards);
	}

	public record Card(int index, String html) {
	}

	public Optional<Card> card(int index) {
		return cards.stream().filter(c -> c.index() == index).findFirst();
	}

	/** 일부 카드만 새로 짠 것으로 바꾼 사본 (고치기 결과 합치기) */
	public CardDesign with(CardDesign fixed) {
		var out = new ArrayList<Card>();
		for (Card c : cards) out.add(fixed.card(c.index()).orElse(c));
		String newCss = fixed.css() == null || fixed.css().isBlank() ? css : fixed.css();
		return new CardDesign(concept, newCss, out);
	}
}
