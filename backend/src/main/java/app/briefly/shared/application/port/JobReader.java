package app.briefly.shared.application.port;

import java.util.Optional;
import java.util.UUID;

import app.briefly.shared.domain.JobKind;
import app.briefly.shared.domain.JobStatus;
import app.briefly.shared.domain.UserId;

/** 사용자별 최근 작업 상태와 오늘 사용량을 읽는다. */
public interface JobReader {
	Optional<Snapshot> latestFor(UserId user, UUID requestId, JobKind kind);
	int countToday(UserId user, JobKind kind);
	record Snapshot(JobStatus status, String stage, String error) {}
}
