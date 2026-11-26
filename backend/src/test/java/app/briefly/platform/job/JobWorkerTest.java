package app.briefly.platform.job;

import app.briefly.shared.domain.JobKind;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import app.briefly.platform.ai.LlmException;
import app.briefly.platform.config.BrieflyProperties;
import app.briefly.shared.domain.JobStatus;
import app.briefly.shared.domain.RetryableFailure;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiCaller;

/** 공통 실패 계약으로 바꿔도 재시도 횟수·지연·사용자 문구를 지킨다. */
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
        var props = new BrieflyProperties(null, null, null, null, null, null, null,
                new BrieflyProperties.Worker(true, Duration.ofSeconds(2)), null);
        var worker = new JobWorker(queue, List.of(handler), props);
        assertThat(worker.runOnce()).isTrue();
        assertThat(AiCaller.USER.isBound()).isFalse();
        assertThat(worker.runOnce()).isTrue();
        assertThat(AiCaller.USER.isBound()).isFalse();
    }

	private void checkFailure(RuntimeException error, int attempts, boolean retry, String expectedMessage) {
		JobQueue queue = mock(JobQueue.class);
		JobHandler handler = mock(JobHandler.class);
		Job job = new Job(UUID.randomUUID(), new UserId(UUID.randomUUID()), null, JobKind.GENERATE,
				JobStatus.RUNNING, attempts, 3, "{}", null, null);
		when(queue.claim()).thenReturn(Optional.of(job));
		when(handler.kind()).thenReturn(JobKind.GENERATE);
		when(handler.handle(job)).thenThrow(error);
		var props = new BrieflyProperties(null, null, null, null, null, null, null,
				new BrieflyProperties.Worker(true, Duration.ofSeconds(2)), null);

		assertThat(new JobWorker(queue, List.of(handler), props).runOnce()).isTrue();

		if (retry) {
			verify(queue).retryLater(job.id(), error.getMessage(), Duration.ofSeconds(30));
			verify(handler, never()).onFailed(any(), any());
		} else {
			verify(queue).fail(job.id(), expectedMessage, null);
			verify(handler).onFailed(job, expectedMessage);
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
