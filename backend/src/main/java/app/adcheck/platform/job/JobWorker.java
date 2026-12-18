package app.adcheck.platform.job;

import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.JobLeaseLost;
import app.adcheck.shared.domain.TryLater;
import app.adcheck.shared.domain.ai.AiCaller;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.domain.RetryableFailure;

/**
 * 작업 처리. 대기열에서 하나씩 꺼내 처리한다.
 * 작업이 실패로 끝나면 그 작업에 쓴 제작 크레딧을 돌려준다 (크레딧을 쓰지 않은 작업이면 아무것도 하지 않는다).
 * 실패 기록과 환급은 한 트랜잭션으로 하고, 그래도 못 돌려준 크레딧은 recover 주기에 찾아 돌려준다.
 * 실패 뒤처리(처리기의 onFailed)는 "뒤처리 했음" 표시와 한 트랜잭션으로 하고, 사이에 서버가 꺼지면 recover 주기에 다시 한다.
 * 작업이 도는 동안 따로 생존 신호를 보내므로, 살아 있는 서버의 작업은 다른 서버가 회수하지 않는다.
 * 완료·실패는 이 처리가 가져간 표가 맞을 때만 적힌다 (JobQueue). 처리기의 결과 저장도 같은 표로 막는다 (JobLease):
 * 회수당한 뒤 늦게 끝난 처리는 결과를 저장하지 못하고(JobLeaseLost), 완료·실패·환급도 하지 않는다.
 * poll 한 번은 작업 수와 시간을 제한해, 작업이 계속 들어와도 같은 스케줄러의 회수 주기(recover)가 밀리지 않게 한다.
 */
@Component
public class JobWorker {

	private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

	private final JobQueue queue;
	private final Map<JobKind, JobHandler> handlers = new EnumMap<>(JobKind.class);
	private final boolean enabled;
	private final OutputCredits credits;
	private final TransactionOperations tx;
	/** 종료 신호를 받았는지. 받은 뒤로는 하던 작업만 마치고 새 작업을 가져가지 않는다 */
	private volatile boolean stopping;

	/** recover 한 번에 다시 돌려줄 작업 수 */
	static final int REFUND_BATCH = 100;
	/** 실패를 적은 뒤 이만큼 지나도 뒤처리가 없으면 서버가 꺼진 것으로 보고 recover가 한다 */
	static final Duration HANDLE_FAILED_AFTER = Duration.ofMinutes(1);
	/** poll 한 번에 처리할 최대 작업 수와 시간. 넘으면 다음 poll로 넘겨 recover 같은 다른 주기가 돌게 한다 */
	static final int POLL_BATCH = 20;
	/** 업무 모듈의 TryLater(예: 사진 분석 기다림)로 미룰 수 있는 최대 횟수. 넘으면 실패로 끝내 크레딧을 돌려준다 (DeferJob은 처리기가 정한다) */
	static final int MAX_TRY_LATER = 5;
	static final Duration POLL_TIME = Duration.ofMinutes(1);
	/** 작업이 도는 동안 생존 신호를 보내는 간격 */
	static final Duration BEAT_EVERY = Duration.ofMinutes(1);

	private final Duration beatEvery;

	@Autowired
	public JobWorker(JobQueue queue, List<JobHandler> handlers, AdcheckProperties props, OutputCredits credits,
			PlatformTransactionManager transactions) {
		this(queue, handlers, props, credits, new TransactionTemplate(transactions));
	}

	/** @param tx 실패 기록과 환급을 묶는 트랜잭션 (테스트는 트랜잭션 없이 바로 실행하는 것을 넣는다) */
	JobWorker(JobQueue queue, List<JobHandler> handlers, AdcheckProperties props, OutputCredits credits, TransactionOperations tx) {
		this(queue, handlers, props, credits, tx, BEAT_EVERY);
	}

	/** @param beatEvery 생존 신호 간격 (테스트는 짧게) */
	JobWorker(JobQueue queue, List<JobHandler> handlers, AdcheckProperties props, OutputCredits credits, TransactionOperations tx,
			Duration beatEvery) {
		this.beatEvery = beatEvery;
		this.queue = queue;
		this.credits = credits;
		this.tx = tx;
		handlers.forEach(h -> this.handlers.put(h.kind(), h));
		this.enabled = props.worker().enabled();
	}

	@Scheduled(fixedDelayString = "${adcheck.worker.poll-interval:2s}", initialDelayString = "5s")
	public void poll() {
		if (!enabled) return;
		long until = System.nanoTime() + POLL_TIME.toNanos();
		// 쌓인 작업을 연달아 처리 (종료가 시작되면 지금 작업까지만). 개수·시간 한도를 넘으면 다음 poll에 이어서 한다
		for (int i = 0; i < POLL_BATCH && !stopping && System.nanoTime() < until; i++) {
			if (!runOnce()) return;
		}
	}

	/**
	 * 서버가 꺼지기 시작하면(종료 신호 → 컨텍스트 닫기 시작) 새 작업을 가져가지 않는다.
	 * 스케줄러는 그 뒤에 하던 작업을 30초까지 기다린다 (application.yml). 대기열에 남은 작업은 다음 서버가 가져간다.
	 */
	@EventListener(ContextClosedEvent.class)
	public void stopTakingNewJobs() {
		stopping = true;
	}

	/** 이만큼 생존 신호(locked_at)가 없으면 처리하던 서버가 죽은 것으로 본다. 도는 동안 BEAT_EVERY마다 신호를 갱신한다. */
	static final Duration STALE_AFTER = Duration.ofMinutes(5);

	@Scheduled(fixedDelayString = "5m", initialDelayString = "1m")
	public void recover() {
		if (stopping) return;
		try {
			for (Job job : queue.takeStale(STALE_AFTER)) reclaim(job);
		} catch (RuntimeException e) {
			log.error("멈춘 작업을 찾지 못함", e);
		}
		handleMissedFailures();
		refundMissed();
	}

	/**
	 * 회수한 작업 하나를 되돌리거나 실패로 끝낸다. 한 작업의 오류가 다른 작업의 회수를 막지 않게 따로 잡는다
	 * (끝내지 못한 작업은 생존 신호가 없으니 다음 회수 때 다시 나온다)
	 */
	private void reclaim(Job job) {
		try {
			JobHandler handler = handlers.get(job.kind());
			// 시도 횟수를 넘긴 작업은 되돌리지 않는다. 서버를 죽이는 입력이 끝없이 다시 돌지 않게 한다
			if (handler != null && handler.retryable() && job.attempts() < job.maxAttempts()) {
				if (queue.retryLater(job, "처리가 멈춰 다시 시도합니다", Duration.ZERO))
					log.warn("멈춘 작업을 대기열로 되돌림 id={} kind={}", job.id(), job.kind());
			} else if (handler != null && finish(job, handler)) {
				log.warn("멈춘 작업이 결과를 이미 저장해 완료로 적음 id={} kind={}", job.id(), job.kind());
			} else {
				String msg = "처리가 멈췄습니다. 결과를 확인한 뒤 필요하면 다시 시도해주세요";
				failed(job, handler, msg, null, msg);
				log.warn("멈춘 작업을 실패 처리 id={} kind={}", job.id(), job.kind());
			}
		} catch (RuntimeException e) {
			log.error("멈춘 작업을 정리하지 못함, 다음 회수 때 다시 함 id={}", job.id(), e);
		}
	}

	/** 결과를 이미 저장한 작업이면 완료로 적는다 (실패·환급하지 않는다). @return 완료로 적었으면 true */
	private boolean finish(Job job, JobHandler handler) {
		var result = handler.finishedResult(job);
		return result.isPresent() && queue.done(job, result.get());
	}

	/** 실패를 적은 뒤 뒤처리(onFailed) 전에 서버가 꺼진 작업을 마저 끝낸다 (예: 글이 "만드는 중"으로 남지 않게) */
	void handleMissedFailures() {
		List<Job> missed;
		try {
			missed = queue.failedUnhandled(HANDLE_FAILED_AFTER, REFUND_BATCH);
		} catch (RuntimeException e) {
			log.error("뒤처리 못 한 작업을 찾지 못함", e);
			return;
		}
		for (Job job : missed) {
			log.warn("실패 뒤처리를 마저 함 id={} kind={}", job.id(), job.kind());
			handleFailure(job, handlers.get(job.kind()), job.error());
		}
	}

	/**
	 * 실패로 끝났는데 크레딧을 못 돌려준 작업, 그리고 AI를 부르기 전에 잡아 뒀다가 기한이 지난 크레딧을 찾아 돌려준다.
	 * 같은 번호는 한 번만 돌려주므로 여러 번 불려도 안전하다
	 */
	void refundMissed() {
		try {
			refundFailedJobs();
			expireHolds();
		} catch (RuntimeException e) {
			log.error("못 돌려준 크레딧을 찾지 못함", e);
		}
	}

	private void refundFailedJobs() {
		for (Job job : queue.failedWithUnrefundedCredit(REFUND_BATCH)) {
			try {
				credits.refund(job.user(), job.id());
				log.warn("못 돌려준 크레딧을 돌려줌 id={}", job.id());
			} catch (RuntimeException e) {
				log.error("크레딧을 다시 돌려주지 못함 id={}", job.id(), e);
			}
		}
	}

	/** 기한이 지난 잡아 둔 크레딧. 돌려주는 순간에도 기한이 지났는지 다시 본다 (그 사이 쓰거나 기한을 늘렸으면 돌려주지 않는다) */
	private void expireHolds() {
		for (var hold : queue.expiredCreditHolds(REFUND_BATCH)) {
			try {
				if (credits.expire(hold.user(), hold.id())) log.warn("기한이 지난 잡아 둔 크레딧을 돌려줌 id={}", hold.id());
			} catch (RuntimeException e) {
				log.error("잡아 둔 크레딧을 돌려주지 못함 id={}", hold.id(), e);
			}
		}
	}

	/** @return 작업을 하나 처리했으면 true */
	public boolean runOnce() {
		var claimed = queue.claim();
		if (claimed.isEmpty()) return false;
		Job job = claimed.get();
		if (stopping) {
			// 가져오는 사이에 종료가 시작됐다. 돌리지 않고 대기열로 되돌린다 (다음 서버가 가져간다)
			queue.release(job);
			log.info("종료 중이라 작업을 되돌림 id={} kind={}", job.id(), job.kind());
			return false;
		}
		JobHandler handler = handlers.get(job.kind());
		try {
			if (handler == null) throw new PermanentJobFailure("처리기가 없는 작업 종류: " + job.kind(), null);
			String result;
			try (var beat = JobHeartbeat.start(queue, job, beatEvery)) {
				result = ScopedValue.where(AiCaller.USER, job.user()).where(JobLease.CURRENT, new JobLease(job.id(), job.token()))
						.call(() -> handler.handle(job));
			}
			if (queue.done(job, result)) log.info("작업 완료 id={} kind={}", job.id(), job.kind());
			else log.warn("다른 서버가 회수한 작업이라 결과를 적지 않음 id={} kind={}", job.id(), job.kind());
		} catch (JobLeaseLost e) {
			// 다른 서버가 회수해 갔다. 완료·실패·환급은 회수한 쪽이 정한다
			log.warn("다른 서버가 회수한 작업이라 결과를 저장하지 않고 멈춤 id={} kind={}", job.id(), job.kind());
		} catch (TryLater e) {
			if (!(e instanceof DeferJob) && job.deferrals() >= MAX_TRY_LATER) {
				// 끝없이 미루지 않는다: 실패로 끝내 크레딧을 돌려준다
				log.warn("너무 여러 번 미뤄 실패로 끝냄 id={} reason={}", job.id(), e.getMessage());
				String msg = "준비가 오래 끝나지 않아 만들지 못했습니다. 다시 만들어주세요";
				failed(job, handler, msg, null, msg);
				return true;
			}
			log.info("작업 미룸 id={} delay={} reason={}", job.id(), e.delay(), e.getMessage());
			queue.defer(job, e.getMessage(), e.delay());
		} catch (PermanentJobFailure e) {
			log.info("작업 실패 id={} reason={}", job.id(), e.getMessage());
			failed(job, handler, e.getMessage(), e.payload(), e.getMessage());
		} catch (OutOfMemoryError | StackOverflowError e) {
			// 메모리를 다 쓰게 만드는 입력은 다시 해도 같다. 처리 중으로 남기지 않고 실패로 끝낸다
			log.error("작업이 메모리 한도를 넘김 id={} kind={}", job.id(), job.kind());
			String msg = "자료가 너무 커서 처리하지 못했습니다";
			failed(job, handler, msg, null, msg);
		} catch (RuntimeException e) {
			if (e instanceof RetryableFailure failure) {
				if (failure.temporary() && job.attempts() < job.maxAttempts()) {
					log.warn("작업 일시 오류, 다시 시도 id={} reason={}", job.id(), e.getMessage());
					queue.retryLater(job, e.getMessage(), Duration.ofSeconds(30));
				} else {
					String msg = failure.failureMessage();
					failed(job, handler, msg, null, msg);
				}
				return true;
			}
			log.error("작업 오류 id={}", job.id(), e);
			if (handler != null && handler.retryable() && job.attempts() < job.maxAttempts()) {
				queue.retryLater(job, "일시적인 오류", Duration.ofSeconds(30));
			} else {
				failed(job, handler, "제작 중 오류가 났습니다. 다시 만들어주세요", null, "제작 중 오류");
			}
		}
		return true;
	}

	/** 실패로 끝낸다: 대기열에 실패를 적고, 쓴 크레딧을 돌려주고, 처리기에 알린다. 다른 서버가 회수해 간 작업이면 아무것도 하지 않는다 */
	private void failed(Job job, JobHandler handler, String error, String payload, String reason) {
		boolean mine;
		try {
			// 실패 기록과 환급을 한 트랜잭션으로: 사이에 서버가 꺼져도 둘 중 하나만 남지 않는다
			mine = Boolean.TRUE.equals(tx.execute(status -> {
				if (!queue.fail(job, error, payload)) return false;
				credits.refund(job.user(), job.id());
				return true;
			}));
		} catch (RuntimeException e) {
			// 돌려주기가 실패해도 작업은 처리 중으로 남기지 않고 실패로 끝낸다. 크레딧은 recover가 나중에 돌려준다
			log.error("크레딧을 돌려주지 못함 id={}", job.id(), e);
			mine = queue.fail(job, error, payload);
		}
		if (!mine) {
			log.warn("다른 서버가 회수한 작업이라 실패로 적지 않음 id={} kind={}", job.id(), job.kind());
			return;
		}
		handleFailure(job, handler, reason);
	}

	/**
	 * 실패 뒤처리: "뒤처리 했음" 표시와 처리기의 onFailed를 한 트랜잭션으로 해 한 번만 남긴다.
	 * 실패하면 표시도 되돌려지고 recover가 나중에 다시 한다
	 */
	private void handleFailure(Job job, JobHandler handler, String reason) {
		try {
			tx.executeWithoutResult(status -> {
				if (queue.markFailureHandled(job.id()) && handler != null) handler.onFailed(job, reason);
			});
		} catch (RuntimeException e) {
			log.error("실패 뒤처리를 하지 못함, 나중에 다시 함 id={}", job.id(), e);
		}
	}
}
