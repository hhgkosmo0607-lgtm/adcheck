package app.briefly.publishing.adapter.in.job;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;

import app.briefly.ad.domain.JobStage;
import app.briefly.platform.common.Json;
import app.briefly.platform.job.DeferJob;
import app.briefly.platform.job.Job;
import app.briefly.platform.job.JobHandler;
import app.briefly.platform.job.JobQueue;
import app.briefly.platform.job.PermanentJobFailure;
import app.briefly.publishing.application.PublishHandler;
import app.briefly.shared.domain.JobKind;

/** 작업 형식과 미루기·영구 실패 예외는 대기열 어댑터가 맡는다. */
@Component
public class PublishJob implements JobHandler {
	private final PublishHandler publish;
	private final JobQueue queue;
	private final Json json;
	public PublishJob(PublishHandler publish, JobQueue queue, Json json) {
		this.publish = publish;
		this.queue = queue;
		this.json = json;
	}

	@Override
	public JobKind kind() {
		return JobKind.PUBLISH;
	}

	@Override
	public boolean retryable() {
		return false;
	}

	private Map<String, String> payload(Job job) {
		return json.read(job.payload(), new TypeReference<Map<String, Object>>() {}).entrySet().stream()
			.collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, e -> String.valueOf(e.getValue())));
	}

	@Override
	public void onFailed(Job job, String reason) {
		String id = payload(job).get("postId");
		publish.onFailed(job.user(), job.requestId(), id == null ? null : UUID.fromString(id), reason);
	}

	@Override
	public String handle(Job job) {
		var p = payload(job);
		UUID postId = UUID.fromString(p.get("postId"));
		queue.progress(job.id(), JobStage.PUBLISH.name());
		var result = publish.handle(job.user(), job.requestId(), postId, UUID.fromString(p.get("contentId")),
				UUID.fromString(p.get("igAccountId")), Integer.parseInt(p.getOrDefault("deferrals", "0")));
		return switch (result) {
			case PublishHandler.Result.Success s -> json.write(Map.of("postId", s.postId().toString(), "mediaId", s.mediaId()));
			case PublishHandler.Result.Deferred d -> throw new DeferJob(d.reason(), d.delay());
			case PublishHandler.Result.Failed f -> throw new PermanentJobFailure(f.reason(), null);
		};
	}
}
