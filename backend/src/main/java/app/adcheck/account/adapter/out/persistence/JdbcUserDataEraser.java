package app.adcheck.account.adapter.out.persistence;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import app.adcheck.account.application.port.UserDataEraser;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.UserId;

/**
 * 사용자 한 행을 지워 연결된 업무 데이터를 연쇄 삭제한다.
 * 지우기 전에 그 사용자의 AI 지출을 제공자·달별 합으로만 deleted_user_spend에 더한다 (같은 트랜잭션).
 * 제공자 지출 한도(ProviderSpend)가 탈퇴로 줄지 않게 하려는 것이며, 사용자 번호는 남기지 않는다.
 */
@Repository
public class JdbcUserDataEraser implements UserDataEraser {
	private final UserScopedJdbc db;

	public JdbcUserDataEraser(UserScopedJdbc db) {
		this.db = db;
	}

	@Override
	@Transactional
	public int erase(UserId user) {
		// 사용자 줄을 잠가 같은 사용자의 탈퇴가 동시에 와도 한 번만 더한다 (이미 지웠으면 아무것도 더하지 않는다)
		boolean exists = db.sql(user, "select id from users where id = :userId for update").query().optionalValue().isPresent();
		if (!exists) return 0;
		// 달 경계는 지출 한도(ProviderBudget)와 같은 UTC
		db.sql(user, """
				insert into deleted_user_spend (provider, month, cost_usd)
				select provider, date_trunc('month', created_at at time zone 'UTC')::date, sum(cost_usd)
				from ai_usage where user_id = :userId and provider is not null and cost_usd is not null
				group by 1, 2
				on conflict (provider, month) do update
				set cost_usd = deleted_user_spend.cost_usd + excluded.cost_usd, updated_at = now()
				""").update();
		return db.sql(user, "delete from users where id = :userId").update();
	}
}
