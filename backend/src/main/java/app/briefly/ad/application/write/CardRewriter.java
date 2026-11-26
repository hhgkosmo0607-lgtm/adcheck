package app.briefly.ad.application.write;

import java.util.ArrayList;
import java.util.List;

import app.briefly.ad.application.port.AiFailure;
import app.briefly.ad.application.port.CopyAi;
import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.check.CopyRule;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.write.CopyNormalizer;
import app.briefly.ad.domain.write.EngineFailure;
import app.briefly.ad.domain.write.ReviewRound;

/** 카드 하나를 다시 쓰고 검사하며 정해진 횟수만큼 재시도한다. */
final class CardRewriter {

	private final CopyAi ai;
	private final int maxRetries;
	private final CopyReviewer reviewer;

	CardRewriter(CopyAi ai, int maxRetries, CopyReviewer reviewer) {
		this.ai = ai;
		this.maxRetries = maxRetries;
		this.reviewer = reviewer;
	}

	/**
	 * 카드 하나만 AI가 다시 쓴다 (설계서 "카드별 수정"). 나머지 카드는 그대로.
	 * 전체와 같은 자동 검사·법규 검수를 거치고, 걸리면 이유를 붙여 그 카드만 다시 쓴다.
	 */
	CopyEngine.Rewrite rewriteCard(Brief brief, AdContext ctx, CopyResult copy, int card, String instruction) {
		UsageLog usages = new UsageLog();
		List<ReviewRound> reviews = new ArrayList<>();
		if (card < 1 || card > copy.cards().size()) throw new IllegalArgumentException("없는 카드: " + card);
		var spec = brief.specs().get(card - 1);
		if (spec.slots().isEmpty()) throw new IllegalArgumentException("사진 카드는 글이 없어 다시 쓸 수 없어요");
		if (!brief.template().writesCardCopy()) throw new IllegalArgumentException("사진만 구성의 표지는 직접 고쳐주세요");
		List<String> feedback = List.of();
		List<Problem> last = List.of();
		for (int attempt = 0; attempt <= maxRetries; attempt++) {
			CopyResult candidate;
			try {
				var currentFeedback = feedback;
				CardCopy rewritten = usages.receive(() -> ai.rewrite(brief, ctx, copy, card, spec.role().name(), instruction, currentFeedback));
				var cards = new ArrayList<>(copy.cards());
				cards.set(card - 1, rewritten);
				candidate = CopyNormalizer.normalize(copy.withCards(cards), brief, ctx);
			} catch (AiFailure.BadAnswer e) {
				last = List.of(Problem.format(card, null, CopyRule.JSON_FORMAT, e.getMessage()));
				feedback = List.of(last.getFirst().feedback());
				continue;
			}
			last = CopyValidator.validate(candidate, brief, ctx);
			if (!last.isEmpty()) {
				feedback = last.stream().map(Problem::feedback).toList();
				continue;
			}
			List<Problem> issues = reviewer.review(brief, ctx, candidate, usages);
			reviews.add(new ReviewRound(reviews.size() + 1, issues.isEmpty(), issues));
			if (issues.isEmpty()) return new CopyEngine.Rewrite(candidate, reviews, usages.list());
			last = issues;
			feedback = issues.stream().map(Problem::feedback).toList();
		}
		throw new EngineFailure(card + "번 카드를 다시 쓰지 못했습니다", last, usages.list(), reviews);
	}

}
