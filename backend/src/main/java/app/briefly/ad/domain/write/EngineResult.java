package app.briefly.ad.domain.write;

import java.util.List;

import app.briefly.ad.domain.CopyNotice;
import app.briefly.ad.domain.CopyResult;
import app.briefly.shared.domain.ai.LlmUsage;

/** @param notices 고치기 횟수를 다 써서 코드가 정리한 곳 (자동으로 고친 곳·뺀 카드·확인이 필요한 곳). 검사를 통과했으면 빈 목록 */
public record EngineResult(Plan plan, CopyResult copy, List<ReviewRound> reviews, List<LlmUsage> usages, int copyAttempts,
		List<CopyNotice> notices) {

	public EngineResult {
		reviews = reviews == null ? null : List.copyOf(reviews);
		usages = usages == null ? null : List.copyOf(usages);

		notices = notices == null ? List.of() : List.copyOf(notices);
	}

	public EngineResult(Plan plan, CopyResult copy, List<ReviewRound> reviews, List<LlmUsage> usages, int copyAttempts) {
		this(plan, copy, reviews, usages, copyAttempts, List.of());
	}
}
