package app.adcheck.account.adapter.out.persistence;

import org.springframework.stereotype.Repository;
import app.adcheck.account.application.port.UserDataEraser;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.UserId;

/** 사용자 한 행을 지워 연결된 업무 데이터를 연쇄 삭제한다. */
@Repository
public class JdbcUserDataEraser implements UserDataEraser {
	private final UserScopedJdbc db;
	public JdbcUserDataEraser(UserScopedJdbc db) { this.db = db; }
	@Override
	public int erase(UserId user) {
		return db.sql(user, "delete from users where id = :userId").update();
	}
}
