package app.adcheck.shared.domain.ai;

import java.time.Instant;
import java.util.UUID;

/** 사용자별 호출 기록. 연결 대상이 없는 항목은 null이다. */
public record AiUsageEntry(UUID id, UUID requestId, UUID contentId, UUID productId, LlmUsage usage,
		Outcome outcome, Instant createdAt, boolean editing) {
	public enum Outcome { SUCCEEDED, FAILED }
}
