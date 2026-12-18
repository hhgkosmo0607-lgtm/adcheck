package app.adcheck.page.adapter.in.job;

import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import app.adcheck.page.application.MakePage;
import app.adcheck.page.application.PageRequests;
import app.adcheck.page.domain.Page;
import app.adcheck.platform.common.Json;
import app.adcheck.platform.job.Job;
import app.adcheck.platform.job.JobHandler;
import app.adcheck.platform.job.JobQueue;
import app.adcheck.platform.job.PermanentJobFailure;
import app.adcheck.shared.domain.JobKind;

/** 글 제작 작업. 글 번호는 작업 payload의 pageId에 있다. 진행 단계를 대기열에 알리고, 끝내 실패하면 글에 실패 문구를 남긴다. */
@Component
public class PageJob implements JobHandler {

	private final MakePage make;
	private final JobQueue queue;
	private final Json json;

	public PageJob(MakePage make, JobQueue queue, Json json) {
		this.make = make;
		this.queue = queue;
		this.json = json;
	}

	@Override
	public JobKind kind() {
		return JobKind.PAGE;
	}

	@Override
	public String handle(Job job) {
		Page page = make.make(job.user(), pageId(job), stage -> queue.progress(job, stage.name()));
		// 만들기 전이나 만드는 사이 지워진 글: 셀러는 받은 것이 없으니 실패로 끝내 크레딧을 돌려준다 (작업 대기열이 한 번만 돌려준다)
		if (page == null) throw new PermanentJobFailure("만드는 사이 글이 지워졌습니다", json.write(Map.of("deleted", true)));
		return json.write(Map.of("passed", page.report().passed(), "dropped", page.dropped().size(), "images", page.images().size()));
	}

	@Override
	public void onFailed(Job job, String reason) {
		make.failed(job.user(), pageId(job), reason);
	}

	private UUID pageId(Job job) {
		return UUID.fromString(json.mapper().readTree(job.payload()).path(PageRequests.PAGE_ID).asString());
	}
}
