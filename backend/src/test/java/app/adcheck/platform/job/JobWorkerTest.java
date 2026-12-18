package app.adcheck.platform.job;

import app.adcheck.shared.domain.JobKind;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.transaction.support.TransactionOperations;

import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.JobLeaseLost;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.TryLater;
import app.adcheck.shared.domain.RetryableFailure;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;

/** 공통 실패 계약으로 바꿔도 재시도 횟수·지연·사용자 문구를 지킨다. 실패로 끝나면 제작 크레딧을 돌려준다. */
class JobWorkerTest {

	@ParameterizedTest
	@EnumSource(LlmException.Kind.class)
	void aiFailureKeepsRetryPolicy(LlmException.Kind kind) {
		checkFailure(new LlmException(kind, "시험용 오류"), 1,
				kind == LlmException.Kind.UNAVAILABLE || kind == LlmException.Kind.RATE_LIMIT
						|| kind == LlmException.Kind.BAD_RESPONSE, message(kind));
	}

	@ParameterizedTest
	@EnumSource(LlmException.Kind.class)
	void exhaustedAiFailureKeepsUserMessage(LlmException.Kind kind) {
		checkFailure(new LlmException(kind, "시험용 오류"), 3, false, message(kind));
	}

	@Test
	void workerAcceptsFailureFromAnotherModule() {
		checkFailure(new OtherFailure(), 1, true, "다른 서비스 오류");
		checkFailure(new OtherFailure(), 3, false, "다른 서비스 오류");
	}

    @Test void jobsBindTheirOwnCallerAndClearItAfterEachJob() {
        JobQueue queue = mock(JobQueue.class);
        JobHandler handler = mock(JobHandler.class);
        var first = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE,
                JobStatus.RUNNING, 1, 3, "{}", null, null);
        var second = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE,
                JobStatus.RUNNING, 1, 3, "{}", null, null);
        when(queue.claim()).thenReturn(Optional.of(first), Optional.of(second), Optional.empty());
        when(handler.kind()).thenReturn(JobKind.GENERATE);
        when(handler.handle(any())).thenAnswer(inv -> {
            Job job = inv.getArgument(0);
            assertThat(AiCaller.USER.get()).isEqualTo(job.user());
            return "{}";
        });
        var props = new AdcheckProperties(null, null, null, null, null, null, null,
                new AdcheckProperties.Worker(true, Duration.ofSeconds(2)), null);
        var worker = new JobWorker(queue, List.of(handler), props, mock(OutputCredits.class), TransactionOperations.withoutTransaction());
        assertThat(worker.runOnce()).isTrue();
        assertThat(AiCaller.USER.isBound()).isFalse();
        assertThat(worker.runOnce()).isTrue();
        assertThat(AiCaller.USER.isBound()).isFalse();
    }

	@Test
	void refundFailureStillEndsTheJobAsFailedAndSweepGivesMissedCreditsBack() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		Job job = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE,
				JobStatus.RUNNING, 1, 3, "{}", null, null);
		when(queue.claim()).thenReturn(Optional.of(job));
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.handle(job)).thenThrow(new PermanentJobFailure("그리지 못했습니다", null));
		var props = new AdcheckProperties(null, null, null, null, null, null, null,
				new AdcheckProperties.Worker(true, Duration.ofSeconds(2)), null);
		when(queue.fail(any(), any(), any())).thenReturn(true);
		when(queue.markFailureHandled(job.id())).thenReturn(true);
		OutputCredits credits = mock(OutputCredits.class);
		doThrow(new IllegalStateException("DB 끊김")).when(credits).refund(job.user(), job.id());
		var worker = new JobWorker(queue, List.of(handler), props, credits, TransactionOperations.withoutTransaction());

		worker.runOnce();
		// 실패 기록과 환급을 함께 하다 환급이 실패해도, 실패 기록만은 남겨 처리 중(RUNNING)으로 두지 않는다
		var order = inOrder(queue, credits);
		order.verify(queue).fail(job, "그리지 못했습니다", null);
		order.verify(credits).refund(job.user(), job.id());
		order.verify(queue).fail(job, "그리지 못했습니다", null);
		verify(handler).onFailed(job, "그리지 못했습니다");

		// 다음 recover 주기에 실패했는데 돌려주지 않은 작업을 찾아 돌려준다
		Job missed = new Job(job.id(), job.user(), null, JobKind.GENERATE, JobStatus.FAILED, 1, 3, "{}", null, "그리지 못했습니다");
		when(queue.failedWithUnrefundedCredit(JobWorker.REFUND_BATCH)).thenReturn(List.of(missed));
		doNothing().when(credits).refund(job.user(), job.id());
		worker.recover();
		verify(credits, org.mockito.Mockito.times(2)).refund(job.user(), job.id());
	}

	private static AdcheckProperties props() {
		return new AdcheckProperties(null, null, null, null, null, null, null, new AdcheckProperties.Worker(true, Duration.ofSeconds(2)), null);
	}

	private static Job running() {
		return new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE, JobStatus.RUNNING, 1, 3, "{}", null, null,
				UUID.randomUUID());
	}

	/**
	 * 처리기가 결과를 저장하려다 다른 서버가 회수해 간 것을 알면(JobLeaseLost) 완료·실패·환급·뒤처리를 아무것도 하지 않는다.
	 * 처리하는 동안 이 작업의 표가 범위에 잡혀 있어 저장하는 쪽이 확인할 수 있다
	 */
	@Test
	void lostLeaseWritesNothing() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		Job job = running();
		when(queue.claim()).thenReturn(Optional.of(job));
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.handle(job)).thenAnswer(inv -> {
			assertThat(JobLease.current()).contains(new JobLease(job.id(), job.token()));
			throw new JobLeaseLost(JobLease.current().orElseThrow());
		});
		OutputCredits credits = mock(OutputCredits.class);
		new JobWorker(queue, List.of(handler), props(), credits, TransactionOperations.withoutTransaction()).runOnce();
		verify(queue, never()).done(any(), any());
		verify(queue, never()).fail(any(), any(), any());
		verify(queue, never()).retryLater(any(), any(), any());
		verify(handler, never()).onFailed(any(), any());
		verifyNoInteractions(credits);
		assertThat(JobLease.CURRENT.isBound()).isFalse();
	}

	/** 업무 모듈이 던진 TryLater는 실패로 세지 않고 미룬다 (예: 다른 서버가 사진을 분석 중) */
	@Test
	void tryLaterDefersTheJob() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		Job job = running();
		when(queue.claim()).thenReturn(Optional.of(job));
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.handle(job)).thenThrow(new TryLater("사진 분석이 아직 끝나지 않았습니다", Duration.ofMinutes(1)));
		new JobWorker(queue, List.of(handler), props(), mock(OutputCredits.class), TransactionOperations.withoutTransaction()).runOnce();
		verify(queue).defer(job, "사진 분석이 아직 끝나지 않았습니다", Duration.ofMinutes(1));
		verify(queue, never()).fail(any(), any(), any());
	}

	/**
	 * 업무 모듈의 TryLater를 정한 횟수보다 많이 받으면 실패로 끝내 크레딧을 돌려준다.
	 * 전에는 시도 횟수를 되돌리고 끝없이 미뤄, 분석이 끝나지 않는 사진 하나로 광고가 영영 "만드는 중"이었다
	 */
	@Test
	void tooManyTryLatersFailTheJobAndRefund() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		Job job = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE, JobStatus.RUNNING, 1, 3,
				"{\"deferrals\": " + JobWorker.MAX_TRY_LATER + "}", null, null, UUID.randomUUID());
		when(queue.claim()).thenReturn(Optional.of(job));
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.handle(job)).thenThrow(new TryLater("사진 분석이 아직 끝나지 않았습니다", Duration.ofMinutes(1)));
		when(queue.fail(any(), any(), any())).thenReturn(true);
		when(queue.markFailureHandled(job.id())).thenReturn(true);
		OutputCredits credits = mock(OutputCredits.class);
		new JobWorker(queue, List.of(handler), props(), credits, TransactionOperations.withoutTransaction()).runOnce();
		verify(queue, never()).defer(any(), any(), any());
		verify(queue).fail(any(), any(), any());
		verify(credits).refund(job.user(), job.id());
	}

	/** 처리기가 정하는 DeferJob(인스타 한도 등)은 이 횟수로 막지 않는다 */
	@Test
	void deferJobIsNotCappedByTheWorker() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		Job job = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.PUBLISH, JobStatus.RUNNING, 1, 3,
				"{\"deferrals\": 50}", null, null, UUID.randomUUID());
		when(queue.claim()).thenReturn(Optional.of(job));
		when(handler.kind()).thenReturn(JobKind.PUBLISH);
		when(handler.handle(job)).thenThrow(new DeferJob("한도", Duration.ofHours(1)));
		new JobWorker(queue, List.of(handler), props(), mock(OutputCredits.class), TransactionOperations.withoutTransaction()).runOnce();
		verify(queue).defer(job, "한도", Duration.ofHours(1));
	}

	/**
	 * 작업이 계속 들어와도 poll 한 번은 정해진 개수에서 돌아온다. 전에는 대기열이 빌 때까지 돌아,
	 * 같은 스케줄러를 쓰는 회수 주기(멈춘 작업·실패 뒤처리·크레딧 환급)가 끝없이 밀렸다
	 */
	@Test
	void pollReturnsAfterABatchEvenIfJobsKeepComing() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		when(queue.claim()).thenAnswer(inv -> Optional.of(running()));
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.handle(any())).thenReturn("{}");
		when(queue.done(any(), any())).thenReturn(true);
		new JobWorker(queue, List.of(handler), props(), mock(OutputCredits.class), TransactionOperations.withoutTransaction()).poll();
		verify(queue, times(JobWorker.POLL_BATCH)).claim();
	}

	/** 회수한 작업 하나를 정리하다 오류가 나도 나머지 작업의 회수·실패 뒤처리·환급은 계속한다 */
	@Test
	void oneBrokenReclaimDoesNotStopTheRest() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.retryable()).thenReturn(true);
		Job broken = running();
		Job fine = running();
		when(queue.takeStale(JobWorker.STALE_AFTER)).thenReturn(List.of(broken, fine));
		when(queue.retryLater(broken, "처리가 멈춰 다시 시도합니다", Duration.ZERO)).thenThrow(new IllegalStateException("DB 끊김"));
		when(queue.retryLater(fine, "처리가 멈춰 다시 시도합니다", Duration.ZERO)).thenReturn(true);
		new JobWorker(queue, List.of(handler), props(), mock(OutputCredits.class), TransactionOperations.withoutTransaction()).recover();
		verify(queue).retryLater(fine, "처리가 멈춰 다시 시도합니다", Duration.ZERO);
		verify(queue).failedUnhandled(JobWorker.HANDLE_FAILED_AFTER, JobWorker.REFUND_BATCH);
		verify(queue).failedWithUnrefundedCredit(JobWorker.REFUND_BATCH);
	}

	/**
	 * 마지막 시도에서 결과를 저장한 직후 서버가 꺼진 작업은, 회수할 때 실패·환급하지 않고 완료로 적는다.
	 * 전에는 결과물(광고)이 남았는데 크레딧도 돌려줬다
	 */
	@Test
	void reclaimedJobThatAlreadySavedItsResultIsDoneWithoutRefund() {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		OutputCredits credits = mock(OutputCredits.class);
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.retryable()).thenReturn(true);
		Job last = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE, JobStatus.RUNNING, 3, 3, "{}", null,
				null, UUID.randomUUID());
		when(queue.takeStale(JobWorker.STALE_AFTER)).thenReturn(List.of(last));
		when(handler.finishedResult(last)).thenReturn(Optional.of("{\"contentId\":\"c\"}"));
		when(queue.done(last, "{\"contentId\":\"c\"}")).thenReturn(true);
		new JobWorker(queue, List.of(handler), props(), credits, TransactionOperations.withoutTransaction()).recover();
		verify(queue).done(last, "{\"contentId\":\"c\"}");
		verify(queue, never()).fail(any(), any(), any());
		verify(credits, never()).refund(last.user(), last.id());
		verify(handler, never()).onFailed(any(), any());
	}

	/** 기한이 지난 잡아 둔 크레딧은 expire로 돌려준다 (돌려주는 순간 기한을 다시 보는 쪽) */
	@Test
	void expiredHoldsGoBackThroughTheRecheckingExpire() {
		JobQueue queue = mock(JobQueue.class);
		OutputCredits credits = mock(OutputCredits.class);
		var hold = new JobQueue.CreditHold(new UserId(UUID.randomUUID()), UUID.randomUUID());
		when(queue.expiredCreditHolds(JobWorker.REFUND_BATCH)).thenReturn(List.of(hold));
		new JobWorker(queue, List.of(), props(), credits, TransactionOperations.withoutTransaction()).recover();
		verify(credits).expire(hold.user(), hold.id());
		verify(credits, never()).refund(hold.user(), hold.id());
	}

	private void checkFailure(RuntimeException error, int attempts, boolean retry, String expectedMessage) {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		Job job = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE,
				JobStatus.RUNNING, attempts, 3, "{}", null, null);
		when(queue.claim()).thenReturn(Optional.of(job));
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.handle(job)).thenThrow(error);
		var props = new AdcheckProperties(null, null, null, null, null, null, null,
				new AdcheckProperties.Worker(true, Duration.ofSeconds(2)), null);

		when(queue.fail(any(), any(), any())).thenReturn(true);
		when(queue.retryLater(any(), any(), any())).thenReturn(true);
		when(queue.markFailureHandled(job.id())).thenReturn(true);
		OutputCredits credits = mock(OutputCredits.class);
		assertThat(new JobWorker(queue, List.of(handler), props, credits, TransactionOperations.withoutTransaction()).runOnce()).isTrue();

		if (retry) {
			verify(queue).retryLater(job, error.getMessage(), Duration.ofSeconds(30));
			verify(handler, never()).onFailed(any(), any());
			// 다시 시도하는 동안에는 크레딧을 돌려주지 않는다
			verifyNoInteractions(credits);
		} else {
			verify(queue).fail(job, expectedMessage, null);
			verify(queue).markFailureHandled(job.id());
			verify(handler).onFailed(job, expectedMessage);
			verify(credits).refund(job.user(), job.id());
		}
		verify(queue).claim();
		verifyNoMoreInteractions(queue);
	}

	private String message(LlmException.Kind kind) {
		return switch (kind) {
			case AUTH -> "AI 연결 인증에 실패했습니다. 관리자에게 문의해주세요";
			case INSUFFICIENT_CREDIT -> "AI 잔액이 부족합니다";
			default -> "AI 서비스가 응답하지 않습니다. 잠시 뒤 다시 만들어주세요";
		};
	}

	private static class OtherFailure extends RuntimeException implements RetryableFailure {
		@Override
		public boolean temporary() { return true; }

		@Override
		public String failureMessage() { return "다른 서비스 오류"; }
	}
}
