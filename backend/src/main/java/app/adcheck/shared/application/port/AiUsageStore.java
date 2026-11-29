package app.adcheck.shared.application.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;

/** AI 결과를 받은 곳에서 한 번 기록한다. 조회 구간은 시작 포함·끝 제외다. */
public interface AiUsageStore {
	void record(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome);
	void recordEdit(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome);
	List<AiUsageEntry> list(UserId user, Instant from, Instant to);
}
