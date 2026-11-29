package app.adcheck.ad.application.request;

import java.util.UUID;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.shared.application.port.JobReader;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;

/** 완성된 브리프를 한도 안에서 작업으로 등록한다. 저장·등록 순서를 유지한다. */
public class SubmitAd {
	private final UnitOfWork work;
	private final AdRequestStore requests;
	private final JobReader jobs;
	private final JobScheduler scheduler;
	private final int dailyLimit;

	public SubmitAd(AdRequestStore requests, JobReader jobs, JobScheduler scheduler, int dailyLimit, UnitOfWork work) {
		this.work = work;
		this.requests = requests;
		this.jobs = jobs;
		this.scheduler = scheduler;
		this.dailyLimit = dailyLimit;
	}

	void submitIfComplete(UserId user, UUID id, BriefDraft draft) {
		if (!draft.isComplete()) return;
		work.locked(user, "generate", () -> {
			register(user, id);
			requests.update(user, id, draft, AdRequest.Phase.SUBMITTED);
			return null;
		});
	}

	void enqueue(UserId user, UUID requestId) {
		work.locked(user, "generate", () -> {
			register(user, requestId);
			return null;
		});
	}

	private void register(UserId user, UUID requestId) {
		var last = jobs.latestFor(user, requestId, JobKind.GENERATE);
		if (last.isPresent() && (last.get().status() == JobStatus.QUEUED
				|| last.get().status() == JobStatus.RUNNING)) {
			throw new ConflictException("이미 만들고 있습니다");
		}
		if (jobs.countToday(user, JobKind.GENERATE) >= dailyLimit) {
			throw new ConflictException("오늘 만들 수 있는 횟수(" + dailyLimit + "번)를 모두 썼습니다. 내일 다시 시도해주세요");
		}
		scheduler.enqueue(user, requestId, JobKind.GENERATE, null);
	}
}
