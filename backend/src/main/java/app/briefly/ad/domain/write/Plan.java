package app.briefly.ad.domain.write;

import java.util.List;

import app.briefly.ad.domain.CardRole;

/**
 * 기획 결과. 카드별로 무엇을 말할지와 쓸 사실 번호.
 *
 * @param hook 표지 훅 유형 (QUESTION·NUMBER·PAIN·SCENE·PROMISE·IDENTITY·PROOF, prompts/v1/plan.md). 기획이 정하지 않았으면 null
 */
public record Plan(String angle, String hook, List<PlanCard> cards) {
	public Plan {
		cards = cards == null ? null : List.copyOf(cards);
	}

	public record PlanCard(int index, CardRole role, String intent, List<String> factIds) {
	public PlanCard {
		factIds = factIds == null ? null : List.copyOf(factIds);
	}

	}
}
