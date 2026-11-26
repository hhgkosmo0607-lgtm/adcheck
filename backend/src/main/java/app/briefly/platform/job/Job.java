package app.briefly.platform.job;

import java.util.UUID;

import app.briefly.shared.domain.JobKind;
import app.briefly.shared.domain.JobStatus;
import app.briefly.shared.domain.UserId;

public record Job(UUID id, UserId user, UUID requestId, JobKind kind, JobStatus status, int attempts, int maxAttempts,
		String payload, String stage, String error) {

}
