package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import app.adcheck.support.IntegrationTest;

/**
 * 우리 스키마의 모든 표는 RLS가 켜져 있어야 한다 (V36 방식). 새 표를 더하는 마이그레이션이 RLS 켜기를 잊으면 여기서 실패한다.
 * flyway_schema_history만 뺀다 (Flyway가 쓰는 표라 docs/deploy.md의 SQL로 켠다).
 * Supabase 역할까지 흉내 낸 자세한 확인은 SupabaseDirectAccessTest가 한다.
 */
@IntegrationTest
class RlsEverywhereTest {

	@Autowired
	JdbcClient jdbc;

	@Autowired
	PlatformTransactionManager transactions;

	static final String RLS_OFF = """
			select c.relname from pg_class c join pg_namespace n on n.oid = c.relnamespace
			where n.nspname = current_schema() and c.relkind in ('r', 'p') and not c.relrowsecurity
			  and c.relname <> 'flyway_schema_history'
			order by c.relname
			""";

	@Test
	void everyTableInOurSchemaHasRowLevelSecurityOn() {
		assertThat(jdbc.sql(RLS_OFF).query(String.class).list()).as("RLS가 꺼진 표 (마이그레이션에서 enable row level security)").isEmpty();
	}

	/** 검사가 실제로 잡는지: RLS 없이 만든 표는 목록에 나온다 (트랜잭션을 되돌려 표는 남지 않는다) */
	@Test
	void checkCatchesATableMadeWithoutRls() {
		var tx = new TransactionTemplate(transactions);
		List<String> off = tx.execute(status -> {
			jdbc.sql("create table rls_forgotten (id int)").update();
			var found = jdbc.sql(RLS_OFF).query(String.class).list();
			status.setRollbackOnly();
			return found;
		});
		assertThat(off).contains("rls_forgotten");
	}
}
