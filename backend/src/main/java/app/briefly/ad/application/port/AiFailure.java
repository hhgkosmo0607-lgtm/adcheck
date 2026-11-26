package app.briefly.ad.application.port;

import app.briefly.shared.domain.RetryableFailure;
import app.briefly.shared.domain.ai.LlmUsage;
import java.util.List;

/** AI 호출·응답 실패. 기존 재시도 여부와 사용자 안내를 보존한다. */
public class AiFailure extends RuntimeException implements RetryableFailure {
	private List<LlmUsage> usages = List.of();
	public List<LlmUsage> usages() { return usages; }
	public AiFailure withUsages(List<LlmUsage> usages) { this.usages = List.copyOf(usages); return this; }
	public AiFailure(RuntimeException cause) { super(cause.getMessage(), cause); }
	public boolean temporary() { return getCause() instanceof RetryableFailure f && f.temporary(); }
	public String failureMessage() { return getCause() instanceof RetryableFailure f ? f.failureMessage() : getMessage(); }

	/** 호출은 성공했지만 답을 읽을 수 없음. 카피 재시도의 대상이다. */
	public static class BadAnswer extends AiFailure {
		public BadAnswer(RuntimeException cause) { super(cause); }
	}
}
