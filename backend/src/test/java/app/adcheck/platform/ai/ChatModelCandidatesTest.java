package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.platform.config.LlmProperties;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.Stage;

/** 사용자 키의 쉬는 시간: 키마다 따로, 모델 장애는 함께, 지난 것은 지운다, 키 값은 남기지 않는다 */
class ChatModelCandidatesTest {

	static class MovingClock extends Clock {
		Instant now = Instant.parse("2026-12-01T00:00:00Z");

		@Override
		public ZoneId getZone() {
			return ZoneId.of("UTC");
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	final MovingClock clock = new MovingClock();
	final ModelConfig models = new ModelConfig(null) {
		@Override
		public Models get(Stage stage, String tier) {
			return new Models("main", "backup");
		}
	};
	final ChatModelCandidates choices = new ChatModelCandidates(ChatLlmClient.Provider.OPENROUTER, models,
			new AdcheckProperties.Fal("http://x", "", "BASIC", Duration.ofSeconds(1)), null,
			new LlmProperties("openrouter", null, null, Map.of()), clock);
	final ChatModelCandidates.KeyScope a = ChatModelCandidates.KeyScope.of(new UserId(UUID.randomUUID()), "secret-revision-a");
	final ChatModelCandidates.KeyScope b = ChatModelCandidates.KeyScope.of(new UserId(UUID.randomUUID()), "secret-revision-b");

	@Test
	void rateLimitIsPerKeyButOutageIsShared() {
		choices.failed("main", LlmException.Kind.RATE_LIMIT, a);
		assertThat(choices.candidates(Stage.COPY, a)).containsExactly("backup");
		assertThat(choices.candidates(Stage.COPY, b)).containsExactly("main", "backup");
		assertThat(choices.candidates(Stage.COPY)).containsExactly("main", "backup");

		choices.failed("backup", LlmException.Kind.UNAVAILABLE, a);
		assertThat(choices.candidates(Stage.COPY, b)).containsExactly("main");
	}

	@Test
	void expiredEntriesAreRemovedAndTheKeyIsNotKept() {
		choices.failed("main", LlmException.Kind.RATE_LIMIT, a);
		assertThat(choices.trackedKeys()).isEqualTo(1);
		assertThat(a.toString()).doesNotContain("secret-revision-a");
		clock.now = clock.now.plus(Duration.ofMinutes(16));
		choices.failed("main", LlmException.Kind.RATE_LIMIT, b);
		assertThat(choices.trackedKeys()).isEqualTo(1);
		assertThat(choices.candidates(Stage.COPY, a)).containsExactly("main", "backup");
	}

	@Test
	void changedKeyStartsFresh() {
		UserId user = new UserId(UUID.randomUUID());
		choices.failed("main", LlmException.Kind.RATE_LIMIT, ChatModelCandidates.KeyScope.of(user, "old"));
		assertThat(choices.candidates(Stage.COPY, ChatModelCandidates.KeyScope.of(user, "old"))).containsExactly("backup");
		assertThat(choices.candidates(Stage.COPY, ChatModelCandidates.KeyScope.of(user, "new"))).containsExactly("main", "backup");
	}
}
