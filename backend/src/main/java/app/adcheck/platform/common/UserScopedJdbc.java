package app.adcheck.platform.common;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import app.adcheck.shared.domain.UserId;

/**
 * 사용자 분리 공통 계층.
 *
 * Spring Boot는 DB에 서버 권한으로 붙어 RLS가 적용되지 않는다. 그래서 사용자 데이터 테이블에 대한
 * 모든 쿼리는 이 클래스를 거치고, 쿼리에 :userId 조건이 없으면 실행하지 않는다.
 * JdbcClient를 직접 쓰는 곳은 UserScopeGuardTest가 허용 목록으로 막는다.
 */
@Component
public class UserScopedJdbc {

	private final JdbcClient jdbc;

	public UserScopedJdbc(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public JdbcClient.StatementSpec sql(UserId user, String sql) {
		if (!sql.contains(":userId")) {
			throw new IllegalArgumentException("사용자 조건(:userId)이 없는 쿼리는 실행할 수 없습니다: " + sql);
		}
		return jdbc.sql(sql).param("userId", user.value());
	}
}
