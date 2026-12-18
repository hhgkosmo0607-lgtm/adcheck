package app.adcheck.account.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.account.application.port.CreditStore;
import app.adcheck.account.domain.CreditMonth;
import app.adcheck.account.domain.Plan;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;

/** 달은 한국 시간으로 세고, 한도는 설정에서 오며, 다 쓰면 작업을 등록하지 않는다. */
class MonthlyCreditsTest {

	final UserId user = new UserId(UUID.randomUUID());
	final FakeStore store = new FakeStore();

	@Test
	void monthTurnsAtMidnightKoreanTime() {
		// UTC 11월 30일 15:30 = 한국 12월 1일 0:30
		var credits = credits(Instant.parse("2026-11-30T15:30:00Z"), Map.of(Plan.FREE, 3));
		assertThat(credits.balance(user).month()).isEqualTo(YearMonth.of(2026, 12));
		assertThat(credits(Instant.parse("2026-11-30T14:59:00Z"), Map.of(Plan.FREE, 3)).balance(user).month())
				.isEqualTo(YearMonth.of(2026, 11));
	}

	@Test
	void spendsUntilEmptyThenRefusesWithoutEnqueueing() {
		var credits = credits(Instant.parse("2026-11-15T00:00:00Z"), Map.of(Plan.FREE, 2, Plan.PAID, 50));
		List<UUID> enqueued = new ArrayList<>();
		credits.spend(user, () -> add(enqueued));
		credits.spend(user, () -> add(enqueued));
		assertThatThrownBy(() -> credits.spend(user, () -> add(enqueued))).isInstanceOf(ConflictException.class)
				.hasMessage("이번 달 만들 수 있는 횟수(2번)를 모두 썼어요. 다음 달 1일에 다시 채워져요");
		assertThat(enqueued).hasSize(2);
		assertThat(store.links).containsOnlyKeys(enqueued.toArray(UUID[]::new));

		credits.refund(user, enqueued.getFirst());
		assertThat(credits.balance(user).remaining()).isEqualTo(1);

		store.plan = Plan.PAID;
		CreditMonth paid = credits.balance(user);
		assertThat(paid.allowance()).isEqualTo(50);
		assertThat(paid.remaining()).isEqualTo(49);
	}

	@Test
	void planMissingFromConfigGetsNothing() {
		var credits = credits(Instant.parse("2026-11-15T00:00:00Z"), Map.of(Plan.FREE, 2));
		store.plan = Plan.PAID;
		assertThat(credits.balance(user).allowance()).isZero();
		assertThatThrownBy(() -> credits.spend(user, UUID::randomUUID)).isInstanceOf(ConflictException.class);
	}

	@Test
	void remainingNeverGoesBelowZero() {
		assertThat(new CreditMonth(Plan.FREE, YearMonth.of(2026, 11), 2, 0, 5).remaining()).isZero();
		assertThat(new CreditMonth(Plan.FREE, YearMonth.of(2026, 11), 2, 3, 4).remaining()).isEqualTo(1);
	}

	private static UUID add(List<UUID> list) {
		UUID id = UUID.randomUUID();
		list.add(id);
		return id;
	}

	private MonthlyCredits credits(Instant now, Map<Plan, Integer> monthly) {
		return new MonthlyCredits(store, monthly, ZoneId.of("Asia/Seoul"), now::toEpochMilli);
	}

	static class FakeStore implements CreditStore {
		Plan plan;
		final Map<LocalDate, Integer> used = new HashMap<>();
		final Map<UUID, LocalDate> links = new HashMap<>();

		public Optional<Plan> plan(UserId user) {
			return Optional.ofNullable(plan);
		}

		public Usage usage(UserId user, LocalDate month) {
			return new Usage(used.getOrDefault(month, 0), 0);
		}

		public boolean take(UserId user, LocalDate month, int allowance) {
			if (used.getOrDefault(month, 0) >= allowance) return false;
			used.merge(month, 1, Integer::sum);
			return true;
		}

		public boolean hold(UserId user, LocalDate month, int allowance, UUID hold) {
			if (!take(user, month, allowance)) return false;
			holds.put(hold, month);
			return true;
		}

		final Map<UUID, LocalDate> holds = new HashMap<>();

		public boolean useHold(UserId user, UUID hold, UUID jobId) {
			LocalDate month = holds.remove(hold);
			if (month == null) return false;
			links.put(jobId, month);
			return true;
		}

		public boolean keepHold(UserId user, UUID hold) {
			return holds.containsKey(hold);
		}

		public boolean expireHold(UserId user, UUID hold) {
			return refund(user, hold);
		}

		public void link(UserId user, UUID jobId, LocalDate month) {
			links.put(jobId, month);
		}

		public boolean refund(UserId user, UUID jobId) {
			LocalDate month = links.remove(jobId);
			if (month == null) month = holds.remove(jobId);
			if (month == null) return false;
			used.merge(month, -1, Integer::sum);
			return true;
		}
	}
}
