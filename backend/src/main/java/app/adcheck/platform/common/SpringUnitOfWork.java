package app.adcheck.platform.common;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;

/**
 * DB 저장 구간만 묶는다. 잠금은 트랜잭션이 끝나면 자동으로 풀린다.
 * 작업 안에서 부르면 그 작업을 아직 가졌는지 먼저 확인한다 (다른 서버가 회수해 갔으면 저장하지 않고 JobLeaseLost).
 */
@Component
public class SpringUnitOfWork implements UnitOfWork {
	private final TransactionTemplate transactions;
	private final UserScopedJdbc db;
	private final JobLeases leases;

	public SpringUnitOfWork(PlatformTransactionManager manager, UserScopedJdbc db, JobLeases leases) {
		this.transactions = new TransactionTemplate(manager);
		this.db = db;
		this.leases = leases;
	}

	@Override
	public <T> T locked(UserId user, String scope, Supplier<T> action) {
		return transactions.execute(status -> {
			db.sql(user, "select pg_advisory_xact_lock(hashtextextended(cast(:userId as text) || ':' || :scope, 0))")
					.param("scope", scope).query((rs, row) -> true).single();
			leases.hold();
			return action.get();
		});
	}
}
