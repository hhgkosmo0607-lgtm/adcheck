package app.adcheck.account.adapter.out.persistence;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import app.adcheck.account.application.port.CreditStore;
import app.adcheck.account.domain.Plan;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.UserId;

/**
 * 크레딧 표 (V34). 쓰기는 "남았을 때만 1 늘리기"를 UPDATE 한 문장으로 한다.
 * 같은 줄을 동시에 바꾸려는 요청은 줄 잠금으로 차례를 기다리고, 앞 요청이 끝난 뒤 조건을 다시 보므로 한도를 넘지 않는다.
 */
@Repository
public class CreditRepository implements CreditStore {

	private final UserScopedJdbc db;

	public CreditRepository(UserScopedJdbc db) {
		this.db = db;
	}

	@Override
	public Optional<Plan> plan(UserId user) {
		return db.sql(user, "select plan from credit_plans where user_id = :userId")
				.query((rs, row) -> Plan.valueOf(rs.getString("plan"))).optional();
	}

	@Override
	public Usage usage(UserId user, LocalDate month) {
		return db.sql(user, "select used, extra from credit_months where user_id = :userId and month = :month")
				.param("month", month).query((rs, row) -> new Usage(rs.getInt("used"), rs.getInt("extra"))).optional()
				.orElse(new Usage(0, 0));
	}

	@Override
	public boolean take(UserId user, LocalDate month, int allowance) {
		db.sql(user, "insert into credit_months (user_id, month) values (:userId, :month) on conflict do nothing")
				.param("month", month).update();
		return db.sql(user, """
				update credit_months set used = used + 1, updated_at = now()
				where user_id = :userId and month = :month and used < :allowance + extra
				""").param("month", month).param("allowance", allowance).update() == 1;
	}

	@Override
	public boolean hold(UserId user, LocalDate month, int allowance, UUID hold) {
		db.sql(user, "insert into credit_months (user_id, month) values (:userId, :month) on conflict do nothing")
				.param("month", month).update();
		return db.sql(user, """
				with taken as (
				    update credit_months set used = used + 1, updated_at = now()
				    where user_id = :userId and month = :month and used < :allowance + extra
				    returning month)
				insert into credit_spends (job_id, user_id, month, held_until)
				select :hold, :userId, month, now() + interval '30 minutes' from taken
				""").param("month", month).param("allowance", allowance).param("hold", hold).update() == 1;
	}

	@Override
	public boolean useHold(UserId user, UUID hold, UUID jobId) {
		return db.sql(user, """
				update credit_spends set job_id = :jobId, held_until = null
				where user_id = :userId and job_id = :hold and held_until > now() and refunded_at is null
				""").param("jobId", jobId).param("hold", hold).update() == 1;
	}

	@Override
	public boolean keepHold(UserId user, UUID hold) {
		return db.sql(user, """
				update credit_spends set held_until = now() + interval '30 minutes'
				where user_id = :userId and job_id = :hold and held_until is not null and refunded_at is null
				""").param("hold", hold).update() == 1;
	}

	@Override
	public boolean expireHold(UserId user, UUID hold) {
		return db.sql(user, """
				with back as (
				    update credit_spends set refunded_at = now()
				    where user_id = :userId and job_id = :hold and held_until < now() and refunded_at is null
				    returning month)
				update credit_months m set used = greatest(m.used - 1, 0), updated_at = now()
				from back where m.user_id = :userId and m.month = back.month
				""").param("hold", hold).update() == 1;
	}

	@Override
	public void link(UserId user, UUID jobId, LocalDate month) {
		db.sql(user, "insert into credit_spends (job_id, user_id, month) values (:jobId, :userId, :month)")
				.param("jobId", jobId).param("month", month).update();
	}

	@Override
	public boolean refund(UserId user, UUID jobId) {
		return db.sql(user, """
				with back as (
				    update credit_spends set refunded_at = now()
				    where user_id = :userId and job_id = :jobId and refunded_at is null
				    returning month)
				update credit_months m set used = greatest(m.used - 1, 0), updated_at = now()
				from back where m.user_id = :userId and m.month = back.month
				""").param("jobId", jobId).update() == 1;
	}
}
