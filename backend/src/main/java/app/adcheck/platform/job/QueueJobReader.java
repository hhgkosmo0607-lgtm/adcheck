package app.adcheck.platform.job;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import app.adcheck.shared.application.port.JobReader;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.UserId;

/** 작업 대기열을 업무에 필요한 상태로 읽는다. */
@Component
public class QueueJobReader implements JobReader {
	private final JobQueue queue;
	public QueueJobReader(JobQueue queue) {
		this.queue = queue;
	}

	public Optional<Snapshot> latestFor(UserId user, UUID requestId, JobKind kind) {
		return queue.latestFor(user, requestId, kind).map(j -> new Snapshot(j.status(), j.stage(), j.error()));
	}

	public int countToday(UserId user, JobKind kind) {
		return queue.countToday(user, kind);
	}
}
