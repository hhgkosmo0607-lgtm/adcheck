package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;

/** 기록부 쓰기가 실패해도 광고 제작·편집 흐름으로 오류가 번지지 않는다. */
class AiUsageRepositoryTest {
	final LlmUsage call = new LlmUsage(Stage.COPY, "test", 10, 5, 2, BigDecimal.ZERO, 3);

	@Test
	void failedWriteDoesNotStopTheCaller() {
		var db = mock(UserScopedJdbc.class);
		when(db.sql(any(), anyString())).thenThrow(new IllegalStateException("DB 끊김"));
		var tx = mock(PlatformTransactionManager.class);
		when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
		var repo = new AiUsageRepository(db, tx);
		var user = new UserId(UUID.randomUUID());

		assertThatCode(() -> repo.record(user, UUID.randomUUID(), null, null, List.of(call), Outcome.SUCCEEDED))
				.doesNotThrowAnyException();
		assertThatCode(() -> repo.recordEdit(user, UUID.randomUUID(), null, null, List.of(call), Outcome.FAILED))
				.doesNotThrowAnyException();
		verify(tx, times(2)).rollback(any());
	}

	@Test
	void emptyUsageWritesNothing() {
		var db = mock(UserScopedJdbc.class);
		var tx = mock(PlatformTransactionManager.class);
		new AiUsageRepository(db, tx).record(new UserId(UUID.randomUUID()), null, null, null, List.of(), Outcome.SUCCEEDED);
		verifyNoInteractions(db, tx);
	}
}
