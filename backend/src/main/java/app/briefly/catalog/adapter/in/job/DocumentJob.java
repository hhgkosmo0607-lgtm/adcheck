package app.briefly.catalog.adapter.in.job;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import app.briefly.catalog.application.ManageDocuments;
import app.briefly.catalog.application.ReadDocument;
import app.briefly.catalog.application.port.DocumentReader;
import app.briefly.platform.common.Json;
import app.briefly.platform.job.Job;
import app.briefly.platform.job.JobHandler;
import app.briefly.platform.job.JobQueue;
import app.briefly.platform.job.PermanentJobFailure;
import app.briefly.shared.domain.JobKind;

/**
 * 문서에서 사실 뽑기 작업. 문서 번호는 작업 payload의 documentId에 있다.
 * 읽을 수 없는 문서는 다시 하지 않고 실패로 끝내며, 끝내 실패하면 문서에 실패 문구를 남긴다.
 */
@Component
public class DocumentJob implements JobHandler {

	private final ReadDocument read;
	private final JobQueue queue;
	private final Json json;

	public DocumentJob(ReadDocument read, JobQueue queue, Json json) {
		this.read = read;
		this.queue = queue;
		this.json = json;
	}

	@Override
	public JobKind kind() {
		return JobKind.DOCUMENT;
	}

	@Override
	public String handle(Job job) {
		try {
			var result = read.read(job.user(), documentId(job), stage -> queue.progress(job.id(), stage.name()));
			// 읽는 사이 지워진 문서면 할 일이 없다
			if (result == null) return json.write(Map.of("deleted", true));
			return json.write(Map.of("added", result.added(), "rejected", result.rejected(), "unreadPages", result.unreadPages(),
					"newProducts", result.newProducts()));
		} catch (DocumentReader.Unreadable e) {
			throw new PermanentJobFailure(e.getMessage(), null);
		}
	}

	@Override
	public void onFailed(Job job, String reason) {
		read.failed(job.user(), documentId(job), reason);
	}

	private UUID documentId(Job job) {
		return UUID.fromString(json.mapper().readTree(job.payload()).path(ManageDocuments.DOCUMENT_ID).asString());
	}
}
