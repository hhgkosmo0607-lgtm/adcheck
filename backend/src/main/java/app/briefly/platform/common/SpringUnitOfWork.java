package app.briefly.platform.common;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import app.briefly.shared.application.port.UnitOfWork;
import app.briefly.shared.domain.UserId;

/** DB 저장 구간만 묶는다. 잠금은 트랜잭션이 끝나면 자동으로 풀린다. */
@Component
public class SpringUnitOfWork implements UnitOfWork {
	private final TransactionTemplate transactions;
	private final UserScopedJdbc db;

	public SpringUnitOfWork(PlatformTransactionManager manager, UserScopedJdbc db) {
		this.transactions = new TransactionTemplate(manager);
		this.db = db;
	}

	@Override
	public <T> T locked(UserId user, String scope, Supplier<T> action) {
		return transactions.execute(status -> {
			db.sql(user, "select pg_advisory_xact_lock(hashtextextended(cast(:userId as text) || ':' || :scope, 0))")
					.param("scope", scope).query((rs, row) -> true).single();
			return action.get();
		});
	}
}
