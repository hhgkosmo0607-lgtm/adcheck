package app.briefly.ad.domain.write;

import java.util.List;

import app.briefly.ad.domain.check.Problem;
import app.briefly.shared.domain.ai.LlmUsage;

/**
 * 재시도와 코드 정리로도 문안을 완성하지 못함. 메시지는 사용자에게 그대로 보이는 쉬운 말이고, 검사 문제는 기록용으로만 둔다.
 */
public class EngineFailure extends RuntimeException {

	private final List<Problem> problems;
	private final List<LlmUsage> usages;
	private final List<ReviewRound> reviews;

	public EngineFailure(String message, List<Problem> problems, List<LlmUsage> usages, List<ReviewRound> reviews) {
		super(message);
		this.problems = List.copyOf(problems);
		this.usages = List.copyOf(usages);
		this.reviews = List.copyOf(reviews);
	}

	public List<Problem> problems() {
		return problems;
	}

	public List<LlmUsage> usages() {
		return usages;
	}

	public List<ReviewRound> reviews() {
		return reviews;
	}
}
