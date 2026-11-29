package app.adcheck.platform.job;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import app.adcheck.platform.common.Json;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.UserId;

@Component
public class QueueJobScheduler implements JobScheduler {
	private final JobQueue queue;
	private final Json json;
	public QueueJobScheduler(JobQueue queue, Json json) {
		this.queue = queue;
		this.json = json;
	}

	public UUID enqueue(UserId user, UUID requestId, JobKind kind, Map<String, String> payload) {
		return queue.enqueue(user, requestId, kind, payload == null ? null : json.write(payload));
	}
}
