package app.adcheck.ad.application.request;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.shared.application.port.JobReader;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;

/** 완성된 브리프를 한도 안에서 작업으로 등록한다. 등록할 때 제작 크레딧을 1개 쓴다. 저장·등록 순서를 유지한다. */
public class SubmitAd {
	private static final Logger log = LoggerFactory.getLogger(SubmitAd.class);
	/** 잡아 둔 크레딧을 쓰는 동안 기한(30분)을 늘리는 간격 */
	static final Duration KEEP_EVERY = Duration.ofMinutes(5);
	private final UnitOfWork work;
	private final AdRequestStore requests;
	private final JobReader jobs;
	private final JobScheduler scheduler;
	private final int dailyLimit;
	private final OutputCredits credits;
	private Duration keepEvery = KEEP_EVERY;

	public SubmitAd(AdRequestStore requests, JobReader jobs, JobScheduler scheduler, int dailyLimit, UnitOfWork work,
			OutputCredits credits) {
		this.work = work;
		this.requests = requests;
		this.jobs = jobs;
		this.scheduler = scheduler;
		this.dailyLimit = dailyLimit;
		this.credits = credits;
	}

	/** 테스트용: 기한을 늘리는 간격 */
	SubmitAd keepingEvery(Duration every) {
		this.keepEvery = every;
		return this;
	}

	/** 안내용으로 먼저 본다 (AI를 부르거나 저장하기 전). 실제로 막는 것은 등록할 때의 차감이다 */
	void checkAvailable(UserId user) {
		requireDailyLeft(user);
		credits.requireLeft(user);
	}

	/**
	 * AI를 부르기 전에: 하루 한도를 보고 크레딧 1개를 잡아 둔다 (DB 한 문장).
	 * 마지막 크레딧에 두 요청이 동시에 와도 하나만 AI까지 간다. 잡은 것은 submitIfComplete로 쓰고, 끝나면 release로 놓는다.
	 */
	UUID hold(UserId user) {
		requireDailyLeft(user);
		return credits.hold(user);
	}

	/**
	 * 잡아 둔 크레딧을 쓰는 동안(AI를 부르는 동안) 기한을 늘린다. 닫으면 멈춘다.
	 * AI가 오래 걸려도 기한이 지나 돌려받는 일(그 사이 다른 요청이 마지막 크레딧을 잡는 일)이 없다. hold가 null이면 null
	 */
	Kept keep(UserId user, UUID hold) {
		if (hold == null) return null;
		var keeper = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("credit-hold").factory());
		keeper.scheduleWithFixedDelay(() -> {
			try {
				credits.keep(user, hold);
			} catch (RuntimeException e) {
				log.warn("잡아 둔 크레딧의 기한을 늘리지 못함 hold={}", hold, e);
			}
		}, keepEvery.toMillis(), keepEvery.toMillis(), TimeUnit.MILLISECONDS);
		return keeper::shutdownNow;
	}

	/** 기한 늘리기를 멈춘다 (닫기가 예외를 던지지 않는다) */
	interface Kept extends AutoCloseable {
		@Override
		void close();
	}

	/**
	 * 잡아 둔 크레딧을 놓는다. 이미 작업에 썼으면 아무것도 하지 않는다.
	 * 놓기가 실패해도 던지지 않는다: 등록이 이미 끝났으면 그 성공을, 실패였으면 원래 오류를 지킨다. 못 놓은 것은 기한이 지나면 회수 주기가 돌려준다
	 */
	void release(UserId user, UUID hold) {
		if (hold == null) return;
		try {
			credits.refund(user, hold);
		} catch (RuntimeException e) {
			log.warn("잡아 둔 크레딧을 놓지 못함, 기한이 지나면 돌려줌 hold={}", hold, e);
		}
	}

	void submitIfComplete(UserId user, UUID id, BriefDraft draft) {
		submitIfComplete(user, id, draft, null);
	}

	/** @param hold 잡아 둔 크레딧 (없으면 null). 있으면 그것으로 등록한다 */
	void submitIfComplete(UserId user, UUID id, BriefDraft draft, UUID hold) {
		if (!draft.isComplete()) return;
		work.locked(user, "generate", () -> {
			register(user, id, hold);
			requests.update(user, id, draft, AdRequest.Phase.SUBMITTED);
			return null;
		});
	}

	void enqueue(UserId user, UUID requestId) {
		work.locked(user, "generate", () -> {
			register(user, requestId, null);
			return null;
		});
	}

	private void requireDailyLeft(UserId user) {
		if (jobs.countToday(user, JobKind.GENERATE) >= dailyLimit) {
			throw new ConflictException("오늘 만들 수 있는 횟수(" + dailyLimit + "번)를 모두 썼습니다. 내일 다시 시도해주세요");
		}
	}

	private void register(UserId user, UUID requestId, UUID hold) {
		var last = jobs.latestFor(user, requestId, JobKind.GENERATE);
		if (last.isPresent() && (last.get().status() == JobStatus.QUEUED
				|| last.get().status() == JobStatus.RUNNING)) {
			throw new ConflictException("이미 만들고 있습니다");
		}
		requireDailyLeft(user);
		credits.spend(user, hold, () -> scheduler.enqueue(user, requestId, JobKind.GENERATE, null));
	}
}
