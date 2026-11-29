package app.adcheck.platform.job;

import java.util.UUID;

import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;

public record Job(UUID id, UserId user, UUID requestId, JobKind kind, JobStatus status, int attempts, int maxAttempts,
		String payload, String stage, String error) {

}
