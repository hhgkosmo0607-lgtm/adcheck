package app.adcheck.platform.job;

import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;

/** 서버가 꺼지기 시작하면(종료 신호) 하던 작업만 마치고 새 작업은 가져가지 않는다. 남은 작업은 다음 서버가 가져간다. */
class JobWorkerShutdownTest {

	final JobQueue queue = mock(JobQueue.class);
	final JobHandler handler = handler();
	final JobWorker worker = new JobWorker(queue, List.of(handler), new AdcheckProperties(null, null, null, null, null, null, null,
			new AdcheckProperties.Worker(true, Duration.ofSeconds(2)), null), mock(OutputCredits.class),
			TransactionOperations.withoutTransaction());

	static JobHandler handler() {
		JobHandler h = mock(JobHandler.class);
		when(h.kind()).thenReturn(JobKind.GENERATE);
		return h;
	}

	static Job job() {
		return new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE, JobStatus.RUNNING, 1, 3, "{}", null, null);
	}

	@Test
	void afterShutdownStartsNoJobIsTakenAndNothingIsRecovered() {
		worker.stopTakingNewJobs();
		worker.poll();
		worker.recover();
		verify(queue, never()).claim();
		verify(queue, never()).takeStale(any());
	}

	@Test
	void shutdownDuringAJobFinishesItButTakesNoNext() {
		when(queue.claim()).thenReturn(Optional.of(job()), Optional.of(job()), Optional.empty());
		when(handler.handle(any())).thenAnswer(inv -> {
			worker.stopTakingNewJobs();
			return "{}";
		});
		worker.poll();
		verify(queue, times(1)).claim();
		verify(queue, times(1)).done(any(), any());
	}

	/** 플래그를 본 뒤 작업을 가져가는 사이에 종료가 시작되면, 가져온 작업은 돌리지 않고 대기열로 되돌린다 */
	@Test
	void shutdownWhileTakingAJobPutsItBackUnrun() {
		Job taken = job();
		when(queue.claim()).thenAnswer(inv -> {
			worker.stopTakingNewJobs();
			return Optional.of(taken);
		});
		worker.poll();
		verify(handler, never()).handle(any());
		verify(queue).release(taken.id());
		verify(queue, never()).done(any(), any());
	}
}
