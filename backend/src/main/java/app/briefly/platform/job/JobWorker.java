package app.briefly.platform.job;

import app.briefly.shared.domain.JobKind;
import app.briefly.shared.domain.ai.AiCaller;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import app.briefly.platform.config.BrieflyProperties;
import app.briefly.shared.domain.RetryableFailure;

/**
 * 작업 처리. 대기열에서 하나씩 꺼내 처리한다.
 * MVP는 API 서버와 같은 앱에서 돈다. 사용자가 늘면 이 부분만 떼어 여러 대로 늘린다 (claim이 SKIP LOCKED라 안전).
 */
@Component
public class JobWorker {

	private static final Logger log = LoggerFactory.getLogger(JobWorker.class);

	private final JobQueue queue;
	private final Map<JobKind, JobHandler> handlers = new EnumMap<>(JobKind.class);
	private final boolean enabled;

	public JobWorker(JobQueue queue, List<JobHandler> handlers, BrieflyProperties props) {
		this.queue = queue;
		handlers.forEach(h -> this.handlers.put(h.kind(), h));
		this.enabled = props.worker().enabled();
	}

	@Scheduled(fixedDelayString = "${briefly.worker.poll-interval:2s}", initialDelayString = "5s")
	public void poll() {
		if (!enabled) return;
		while (runOnce()) {
			// 쌓인 작업을 연달아 처리
		}
	}

	/** 이만큼 생존 신호(locked_at)가 없으면 처리하던 서버가 죽은 것으로 본다. 단계마다 신호를 갱신한다. */
	static final Duration STALE_AFTER = Duration.ofMinutes(30);

	@Scheduled(fixedDelayString = "5m", initialDelayString = "1m")
	public void recover() {
		for (Job job : queue.takeStale(STALE_AFTER)) {
			JobHandler handler = handlers.get(job.kind());
			// 시도 횟수를 넘긴 작업은 되돌리지 않는다. 서버를 죽이는 입력이 끝없이 다시 돌지 않게 한다
			if (handler != null && handler.retryable() && job.attempts() < job.maxAttempts()) {
				queue.retryLater(job.id(), "처리가 멈춰 다시 시도합니다", Duration.ZERO);
				log.warn("멈춘 작업을 대기열로 되돌림 id={} kind={}", job.id(), job.kind());
			} else {
				String msg = "처리가 멈췄습니다. 결과를 확인한 뒤 필요하면 다시 시도해주세요";
				queue.fail(job.id(), msg, null);
				if (handler != null) handler.onFailed(job, msg);
				log.warn("멈춘 작업을 실패 처리 id={} kind={}", job.id(), job.kind());
			}
		}
	}

	/** @return 작업을 하나 처리했으면 true */
	public boolean runOnce() {
		var claimed = queue.claim();
		if (claimed.isEmpty()) return false;
		Job job = claimed.get();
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
			queue.fail(job.id(), e.getMessage(), e.payload());
			if (handler != null) handler.onFailed(job, e.getMessage());
		} catch (OutOfMemoryError | StackOverflowError e) {
			// 메모리를 다 쓰게 만드는 입력은 다시 해도 같다. 처리 중으로 남기지 않고 실패로 끝낸다
			log.error("작업이 메모리 한도를 넘김 id={} kind={}", job.id(), job.kind());
			String msg = "자료가 너무 커서 처리하지 못했습니다";
			queue.fail(job.id(), msg, null);
			if (handler != null) handler.onFailed(job, msg);
		} catch (RuntimeException e) {
			if (e instanceof RetryableFailure failure) {
				if (failure.temporary() && job.attempts() < job.maxAttempts()) {
					log.warn("작업 일시 오류, 다시 시도 id={} reason={}", job.id(), e.getMessage());
					queue.retryLater(job.id(), e.getMessage(), Duration.ofSeconds(30));
				} else {
					String msg = failure.failureMessage();
					queue.fail(job.id(), msg, null);
					handler.onFailed(job, msg);
				}
				return true;
			}
			log.error("작업 오류 id={}", job.id(), e);
			if (handler != null && handler.retryable() && job.attempts() < job.maxAttempts()) {
				queue.retryLater(job.id(), "일시적인 오류", Duration.ofSeconds(30));
			} else {
				queue.fail(job.id(), "제작 중 오류가 났습니다. 다시 만들어주세요", null);
				if (handler != null) handler.onFailed(job, "제작 중 오류");
			}
		}
		return true;
	}
}
