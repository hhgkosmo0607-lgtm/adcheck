package app.adcheck.platform.job;

import app.adcheck.shared.domain.JobKind;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
import app.adcheck.shared.domain.JobStatus;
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
		OutputCredits credits = mock(OutputCredits.class);
		doThrow(new IllegalStateException("DB 끊김")).when(credits).refund(job.user(), job.id());
		var worker = new JobWorker(queue, List.of(handler), props, credits, TransactionOperations.withoutTransaction());

		worker.runOnce();
		// 실패 기록과 환급을 함께 하다 환급이 실패해도, 실패 기록만은 남겨 처리 중(RUNNING)으로 두지 않는다
		var order = inOrder(queue, credits);
		order.verify(queue).fail(job.id(), "그리지 못했습니다", null);
		order.verify(credits).refund(job.user(), job.id());
		order.verify(queue).fail(job.id(), "그리지 못했습니다", null);
		verify(handler).onFailed(job, "그리지 못했습니다");

		// 다음 recover 주기에 실패했는데 돌려주지 않은 작업을 찾아 돌려준다
		Job missed = new Job(job.id(), job.user(), null, JobKind.GENERATE, JobStatus.FAILED, 1, 3, "{}", null, "그리지 못했습니다");
		when(queue.failedWithUnrefundedCredit(JobWorker.REFUND_BATCH)).thenReturn(List.of(missed));
		doNothing().when(credits).refund(job.user(), job.id());
		worker.recover();
		verify(credits, org.mockito.Mockito.times(2)).refund(job.user(), job.id());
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

		OutputCredits credits = mock(OutputCredits.class);
		assertThat(new JobWorker(queue, List.of(handler), props, credits, TransactionOperations.withoutTransaction()).runOnce()).isTrue();

		if (retry) {
			verify(queue).retryLater(job.id(), error.getMessage(), Duration.ofSeconds(30));
			verify(handler, never()).onFailed(any(), any());
			// 다시 시도하는 동안에는 크레딧을 돌려주지 않는다
			verifyNoInteractions(credits);
		} else {
			verify(queue).fail(job.id(), expectedMessage, null);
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
