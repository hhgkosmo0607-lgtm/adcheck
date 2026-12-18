package app.adcheck.ad.application.request;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.shared.application.port.JobReader;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;

/** AI를 부르는 동안 잡아 둔 크레딧을 지키고, 놓기가 실패해도 요청의 결과를 바꾸지 않는다 */
class SubmitAdTest {

	final OutputCredits credits = mock(OutputCredits.class);
	final SubmitAd submit = new SubmitAd(mock(AdRequestStore.class), mock(JobReader.class), mock(JobScheduler.class), 10,
			mock(UnitOfWork.class), credits);
	final UserId user = new UserId(UUID.randomUUID());
	final UUID hold = UUID.randomUUID();

	/**
	 * AI가 오래 걸리는 동안 잡아 둔 크레딧의 기한을 늘린다. 전에는 30분이 지나면 회수 주기가 돌려줘,
	 * 그 사이 다른 요청이 마지막 크레딧을 잡고 AI를 또 불렀다
	 */
	@Test
	void holdIsKeptAliveWhileTheRequestRuns() {
		try (var kept = submit.keepingEvery(Duration.ofMillis(50)).keep(user, hold)) {
			verify(credits, timeout(2_000).atLeast(2)).keep(user, hold);
		}
	}

	/**
	 * 등록이 끝난 뒤 놓기에서 DB 오류가 나도 던지지 않는다. 전에는 이미 등록된 광고가 있는데 사용자는 오류를 받아,
	 * 다시 요청해 크레딧을 또 썼다. 못 놓은 것은 기한이 지나면 회수 주기가 돌려준다
	 */
	@Test
	void releaseFailureKeepsTheRequestResult() {
		doThrow(new IllegalStateException("DB 끊김")).when(credits).refund(user, hold);
		assertThatCode(() -> submit.release(user, hold)).doesNotThrowAnyException();
		verify(credits, atLeast(1)).refund(user, hold);
	}
}
