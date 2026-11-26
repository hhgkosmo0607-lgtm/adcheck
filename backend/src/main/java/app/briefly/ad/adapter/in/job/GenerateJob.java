package app.briefly.ad.adapter.in.job;

import java.util.Map;

import org.springframework.stereotype.Component;

import app.briefly.ad.application.generate.GenerateAd;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.write.EngineFailure;
import app.briefly.platform.common.Json;
import app.briefly.platform.job.Job;
import app.briefly.platform.job.JobHandler;
import app.briefly.platform.job.JobQueue;
import app.briefly.platform.job.PermanentJobFailure;
import app.briefly.shared.domain.JobKind;

/** 제작 작업의 진행 상태·완료 JSON·재시도 없는 실패를 대기열에 연결한다. */
@Component
public class GenerateJob implements JobHandler {
	private final GenerateAd generate;
	private final JobQueue queue;
	private final Json json;
	public GenerateJob(GenerateAd generate, JobQueue queue, Json json) {
		this.generate = generate;
		this.queue = queue;
		this.json = json;
	}

	public JobKind kind() {
		return JobKind.GENERATE;
	}

	public String handle(Job job) {
		try {
			var r = generate.generate(job.user(), job.requestId(), stage -> queue.progress(job.id(), stage.name()));
			return json.write(Map.of("contentId", r.contentId().toString(), "version", r.version(), "copyAttempts", r.copyAttempts(),
				"durationMs", r.durationMs(), "autoPublished", r.autoPublished()));
		} catch (GenerateAd.InvalidRequest e) {
			throw new PermanentJobFailure(e.getMessage(), null);
		} catch (EngineFailure f) {
			// 사용자에게는 쉬운 말만 보이고, 내부 검사 문제는 작업 기록(detail)에만 남긴다
			throw new PermanentJobFailure(f.getMessage(), json.write(Map.of("usage", f.usages(), "reviews", f.reviews(),
					"problems", f.problems().stream().map(Problem::feedback).toList())));
		} catch (GenerateAd.RenderFailed e) {
			throw new PermanentJobFailure("카드를 만들지 못했습니다: " + e.getMessage(), json.write(Map.of("usage", e.usages())));
		}
	}

	public void onFailed(Job job, String reason) {
		generate.failed(job.user(), job.requestId());
	}
}
