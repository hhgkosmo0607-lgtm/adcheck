package app.adcheck.platform.job;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 작업이 도는 동안 따로 생존 신호를 보낸다 (작업을 돌리는 스레드는 막혀 있다).
 * 지금 돌리는 이 작업만 갱신한다 (회수해 놓고 정리하지 못한 다른 작업까지 살려 두지 않는다).
 * 닫으면 멈춘다. 신호가 실패해도 작업은 계속한다 (다음 신호에서 다시 한다).
 */
final class JobHeartbeat implements AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(JobHeartbeat.class);

	private final ScheduledExecutorService beat;

	private JobHeartbeat(ScheduledExecutorService beat) {
		this.beat = beat;
	}

	static JobHeartbeat start(JobQueue queue, Job job, Duration every) {
		var beat = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("job-heartbeat").factory());
		beat.scheduleWithFixedDelay(() -> {
			try {
				queue.heartbeat(job);
			} catch (RuntimeException e) {
				log.warn("작업 생존 신호를 보내지 못함 id={}", job.id(), e);
			}
		}, every.toMillis(), every.toMillis(), TimeUnit.MILLISECONDS);
		return new JobHeartbeat(beat);
	}

	@Override
	public void close() {
		beat.shutdownNow();
	}
}
