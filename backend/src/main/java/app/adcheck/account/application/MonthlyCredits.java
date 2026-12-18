package app.adcheck.account.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import app.adcheck.account.application.port.CreditStore;
import app.adcheck.account.domain.CreditMonth;
import app.adcheck.account.domain.Plan;
import app.adcheck.shared.application.port.Clock;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;

/**
 * 달마다 요금제 한도만큼 결과물을 만든다. 요청할 때 1개 쓰고, 작업이 실패하면 돌려준다.
 * 달은 zone(기본 한국 시간)으로 셈한다. 한도는 설정 값이며, 설정에 없는 요금제는 0이다.
 */
public class MonthlyCredits implements OutputCredits {

	private final CreditStore store;
	private final Map<Plan, Integer> monthly;
	private final ZoneId zone;
	private final Clock clock;

	public MonthlyCredits(CreditStore store, Map<Plan, Integer> monthly, ZoneId zone, Clock clock) {
		this.store = store;
		this.monthly = Map.copyOf(monthly);
		this.zone = zone;
		this.clock = clock;
	}

	/** 이번 달 크레딧 */
	public CreditMonth balance(UserId user) {
		YearMonth month = thisMonth();
		Plan plan = plan(user);
		var usage = store.usage(user, month.atDay(1));
		return new CreditMonth(plan, month, allowance(plan), usage.extra(), usage.used());
	}

	@Override
	public UUID spend(UserId user, Supplier<UUID> enqueue) {
		YearMonth month = thisMonth();
		Plan plan = plan(user);
		LocalDate first = month.atDay(1);
		if (!store.take(user, first, allowance(plan))) {
			var usage = store.usage(user, first);
			throw new ConflictException(new CreditMonth(plan, month, allowance(plan), usage.extra(), usage.used()).emptyMessage());
		}
		UUID jobId = enqueue.get();
		store.link(user, jobId, first);
		return jobId;
	}

	@Override
	public UUID hold(UserId user) {
		YearMonth month = thisMonth();
		Plan plan = plan(user);
		LocalDate first = month.atDay(1);
		UUID hold = UUID.randomUUID();
		if (!store.hold(user, first, allowance(plan), hold)) {
			var usage = store.usage(user, first);
			throw new ConflictException(new CreditMonth(plan, month, allowance(plan), usage.extra(), usage.used()).emptyMessage());
		}
		return hold;
	}

	@Override
	public UUID spend(UserId user, UUID hold, Supplier<UUID> enqueue) {
		if (hold == null) return spend(user, enqueue);
		UUID jobId = enqueue.get();
		if (store.useHold(user, hold, jobId)) return jobId;
		// 잡아 둔 것이 기한이 지났거나 돌려받았다. 기한이 지났는데 아직 안 돌려받았으면 먼저 돌려받고 새로 쓴다
		// (그러지 않으면 자기가 잡아 둔 것 때문에 마지막 크레딧에서 거절된다). 없으면 거절되고, 호출하는 쪽 트랜잭션이 등록도 되돌린다
		store.expireHold(user, hold);
		YearMonth month = thisMonth();
		Plan plan = plan(user);
		LocalDate first = month.atDay(1);
		if (!store.take(user, first, allowance(plan))) {
			var usage = store.usage(user, first);
			throw new ConflictException(new CreditMonth(plan, month, allowance(plan), usage.extra(), usage.used()).emptyMessage());
		}
		store.link(user, jobId, first);
		return jobId;
	}

	@Override
	public void keep(UserId user, UUID hold) {
		store.keepHold(user, hold);
	}

	@Override
	public boolean expire(UserId user, UUID hold) {
		return store.expireHold(user, hold);
	}

	@Override
	public void requireLeft(UserId user) {
		CreditMonth now = balance(user);
		if (now.empty()) throw new ConflictException(now.emptyMessage());
	}

	@Override
	public void refund(UserId user, UUID jobId) {
		store.refund(user, jobId);
	}

	private Plan plan(UserId user) {
		return store.plan(user).orElseGet(Plan::basic);
	}

	private int allowance(Plan plan) {
		return Math.max(0, monthly.getOrDefault(plan, 0));
	}

	private YearMonth thisMonth() {
		return YearMonth.from(Instant.ofEpochMilli(clock.millis()).atZone(zone));
	}
}
