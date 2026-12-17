package app.adcheck.platform.job;

import app.adcheck.shared.domain.JobKind;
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
 * MVP는 API 서버와 같은 앱에서 돈다. 사용자가 늘면 이 부분만 떼어 여러 대로 늘린다 (claim이 SKIP LOCKED라 안전).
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

	@Autowired
	public JobWorker(JobQueue queue, List<JobHandler> handlers, AdcheckProperties props, OutputCredits credits,
			PlatformTransactionManager transactions) {
		this(queue, handlers, props, credits, new TransactionTemplate(transactions));
	}

	/** @param tx 실패 기록과 환급을 묶는 트랜잭션 (테스트는 트랜잭션 없이 바로 실행하는 것을 넣는다) */
	JobWorker(JobQueue queue, List<JobHandler> handlers, AdcheckProperties props, OutputCredits credits, TransactionOperations tx) {
		this.queue = queue;
		this.credits = credits;
		this.tx = tx;
		handlers.forEach(h -> this.handlers.put(h.kind(), h));
		this.enabled = props.worker().enabled();
	}

	@Scheduled(fixedDelayString = "${adcheck.worker.poll-interval:2s}", initialDelayString = "5s")
	public void poll() {
		if (!enabled) return;
		while (!stopping && runOnce()) {
			// 쌓인 작업을 연달아 처리 (종료가 시작되면 지금 작업까지만)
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

	/** 이만큼 생존 신호(locked_at)가 없으면 처리하던 서버가 죽은 것으로 본다. 단계마다 신호를 갱신한다. */
	static final Duration STALE_AFTER = Duration.ofMinutes(30);

	@Scheduled(fixedDelayString = "5m", initialDelayString = "1m")
	public void recover() {
		if (stopping) return;
		for (Job job : queue.takeStale(STALE_AFTER)) {
			JobHandler handler = handlers.get(job.kind());
			// 시도 횟수를 넘긴 작업은 되돌리지 않는다. 서버를 죽이는 입력이 끝없이 다시 돌지 않게 한다
			if (handler != null && handler.retryable() && job.attempts() < job.maxAttempts()) {
				queue.retryLater(job.id(), "처리가 멈춰 다시 시도합니다", Duration.ZERO);
				log.warn("멈춘 작업을 대기열로 되돌림 id={} kind={}", job.id(), job.kind());
			} else {
				String msg = "처리가 멈췄습니다. 결과를 확인한 뒤 필요하면 다시 시도해주세요";
				failed(job, handler, msg, null, msg);
				log.warn("멈춘 작업을 실패 처리 id={} kind={}", job.id(), job.kind());
			}
		}
		refundMissed();
	}

	/** 실패로 끝났는데 크레딧을 못 돌려준 작업을 찾아 돌려준다. 같은 작업은 한 번만 돌려주므로 여러 번 불려도 안전하다 */
	void refundMissed() {
		for (Job job : queue.failedWithUnrefundedCredit(REFUND_BATCH)) {
			try {
				credits.refund(job.user(), job.id());
				log.warn("못 돌려준 크레딧을 돌려줌 id={}", job.id());
			} catch (RuntimeException e) {
				log.error("크레딧을 다시 돌려주지 못함 id={}", job.id(), e);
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
			queue.release(job.id());
			log.info("종료 중이라 작업을 되돌림 id={} kind={}", job.id(), job.kind());
			return false;
		}
		JobHandler handler = handlers.get(job.kind());
		try {
			if (handler == null) throw new PermanentJobFailure("처리기가 없는 작업 종류: " + job.kind(), null);
			String result = ScopedValue.where(AiCaller.USER, job.user()).call(() -> handler.handle(job));
			queue.done(job.id(), result);
			log.info("작업 완료 id={} kind={}", job.id(), job.kind());
		} catch (DeferJob e) {
			log.info("작업 미룸 id={} delay={} reason={}", job.id(), e.delay(), e.getMessage());
			queue.defer(job.id(), e.getMessage(), e.delay());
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
					queue.retryLater(job.id(), e.getMessage(), Duration.ofSeconds(30));
				} else {
					String msg = failure.failureMessage();
					failed(job, handler, msg, null, msg);
				}
				return true;
			}
			log.error("작업 오류 id={}", job.id(), e);
			if (handler != null && handler.retryable() && job.attempts() < job.maxAttempts()) {
				queue.retryLater(job.id(), "일시적인 오류", Duration.ofSeconds(30));
			} else {
				failed(job, handler, "제작 중 오류가 났습니다. 다시 만들어주세요", null, "제작 중 오류");
			}
		}
		return true;
	}

	/** 실패로 끝낸다: 대기열에 실패를 적고, 쓴 크레딧을 돌려주고, 처리기에 알린다 */
	private void failed(Job job, JobHandler handler, String error, String payload, String reason) {
		try {
			// 실패 기록과 환급을 한 트랜잭션으로: 사이에 서버가 꺼져도 둘 중 하나만 남지 않는다
			tx.executeWithoutResult(status -> {
				queue.fail(job.id(), error, payload);
				credits.refund(job.user(), job.id());
			});
		} catch (RuntimeException e) {
			// 돌려주기가 실패해도 작업은 처리 중으로 남기지 않고 실패로 끝낸다. 크레딧은 recover가 나중에 돌려준다
			log.error("크레딧을 돌려주지 못함 id={}", job.id(), e);
			queue.fail(job.id(), error, payload);
		}
		if (handler != null) handler.onFailed(job, reason);
	}
}
