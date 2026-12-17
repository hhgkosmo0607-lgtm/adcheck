package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * Supabase Data API로 DB에 직접 붙어 서버를 우회하지 못하게 한다 (V36).
 * Supabase처럼 auth 스키마·auth.uid()·anon·authenticated 역할과 "public의 새 표는 두 역할에 모두 허용"하는 기본 권한을 흉내 낸
 * 별도 DB에, 슈퍼유저가 아닌 마이그레이션 역할(Supabase의 postgres 자리)로 V1부터 끝까지 적용한 뒤
 * 로그인한 사용자(authenticated)로 바꿔 표를 읽고 쓰지 못하는지 본다.
 * V35 뒤에 public에 다른 역할이 가진 표(우리 앱 것이 아님)를 만들어 둔다. V36은 그 표를 건드리지 않아야 한다.
 * 다른 테스트의 DB와 역할이 섞이지 않게 PostgreSQL을 따로 띄운다.
 */
class SupabaseDirectAccessTest {

	static final UUID USER = UUID.randomUUID();
	/** 서버를 우회하면 문제가 되는 표: 크레딧(jobs·credit_*), 검수 결과(reviews·pages), 비용 기록(ai_usage), 남의 파일 경로(assets) */
	static final List<String> KEY_TABLES = List.of("users", "jobs", "reviews", "ai_usage", "assets", "pages", "products",
			"brands", "brand_facts", "contents", "credit_plans", "credit_months", "credit_spends", "product_documents",
			"devices", "user_consents", "posts", "flyway_schema_history");

	static EmbeddedPostgres pg;
	static JdbcClient admin;
	/** V36까지만 적용했을 때 두 역할에 열린 채 남은 우리 표 (V36의 목록에서 빠진 표가 있으면 여기 나온다) */
	static List<String> openAfterV36;
	/** V36까지만 적용했을 때 RLS가 꺼진 우리 표 */
	static List<String> rlsOffAfterV36;

	@BeforeAll
	static void supabaseLikeDatabase() throws IOException {
		pg = EmbeddedPostgres.builder().start();
		admin = JdbcClient.create(pg.getPostgresDatabase());
		admin.sql("""
				create role anon nologin;
				create role authenticated nologin;
				create role migrator login;
				create role other_owner nologin;
				grant usage, create on schema public to migrator;
				create schema auth;
				create function auth.uid() returns uuid language sql stable
				    as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
				grant usage on schema auth to anon, authenticated, migrator;
				grant execute on function auth.uid() to anon, authenticated;
				grant usage on schema public to anon, authenticated;
				alter default privileges for role migrator in schema public grant all on tables to anon, authenticated;
				alter default privileges for role migrator in schema public grant all on sequences to anon, authenticated;
				alter default privileges for role migrator in schema public grant all on functions to anon, authenticated;
				""").update();
		var migrator = pg.getDatabase("migrator", "postgres");
		Flyway.configure().dataSource(migrator).locations("classpath:db/migration").target("35").load().migrate();
		// 운영 중 누가 대시보드에서 public에 만든 남의 표 (V36이 건드리면 안 된다)
		admin.sql("""
				create table public.other_notes (id bigserial primary key, note text);
				alter table public.other_notes owner to other_owner;
				alter table public.other_notes enable row level security;
				create policy other_notes_read on public.other_notes for select to authenticated using (true);
				grant select on public.other_notes to authenticated;
				grant usage on sequence public.other_notes_id_seq to authenticated;
				""").update();
		Flyway.configure().dataSource(migrator).locations("classpath:db/migration").target("36").load().migrate();
		openAfterV36 = admin.sql("""
				select c.relname from pg_class c join pg_namespace n on n.oid = c.relnamespace and n.nspname = 'public'
				where c.relowner = 'migrator'::regrole and c.relkind in ('r', 'p', 'S') and c.relname <> 'flyway_schema_history'
				  and (has_table_privilege('authenticated', c.oid, 'SELECT') or has_table_privilege('anon', c.oid, 'SELECT'))
				""").query(String.class).list();
		rlsOffAfterV36 = admin.sql("""
				select c.relname from pg_class c join pg_namespace n on n.oid = c.relnamespace and n.nspname = 'public'
				where c.relowner = 'migrator'::regrole and c.relkind in ('r', 'p') and not c.relrowsecurity
				  and c.relname <> 'flyway_schema_history'
				""").query(String.class).list();
		Flyway.configure().dataSource(migrator).locations("classpath:db/migration").load().migrate();
		// docs/deploy.md "Data API 닫기" 3번의 SQL (서버가 처음 뜬 뒤 한 번)
		JdbcClient.create(migrator).sql("""
				alter table public.flyway_schema_history enable row level security;
				revoke all on public.flyway_schema_history from anon, authenticated;
				""").update();
		admin.sql("insert into users (id, email) values (:id, 'direct@test.local')").param("id", USER).update();
	}

	/** V36의 표 목록에서 빠진 우리 표가 있으면 Supabase 기본 권한으로 열린 채 남는다 */
	@Test
	void v36CoversEveryTableOurMigrationsMade() {
		assertThat(openAfterV36).as("V36 뒤에도 두 역할에 열린 우리 표·시퀀스 (V36 목록에 더한다)").isEmpty();
		assertThat(rlsOffAfterV36).as("V36 뒤에도 RLS가 꺼진 우리 표 (V36 목록에 더한다)").isEmpty();
	}

	/** 같은 public에 있는 남의 표는 V36이 건드리지 않는다 (마이그레이션도 실패하지 않는다) */
	@Test
	void someoneElsesTableInPublicIsLeftAlone() throws SQLException {
		assertThat(admin.sql("select count(*) from pg_policies where tablename = 'other_notes'").query(Integer.class).single())
				.isEqualTo(1);
		assertThat(admin.sql("select relrowsecurity from pg_class where oid = 'public.other_notes'::regclass")
				.query(Boolean.class).single()).isTrue();
		assertThat(admin.sql("select has_table_privilege('authenticated', 'public.other_notes', 'SELECT')")
				.query(Boolean.class).single()).isTrue();
		assertThat(admin.sql("select has_sequence_privilege('authenticated', 'public.other_notes_id_seq', 'USAGE')")
				.query(Boolean.class).single()).isTrue();
		asSignedInUser("select * from other_notes");
	}

	@AfterAll
	static void stop() throws IOException {
		pg.close();
	}

	@Test
	void noPolicyLetsAnonOrAuthenticatedIn() {
		var left = admin.sql("""
				select tablename || '.' || policyname from pg_policies
				where schemaname = 'public' and roles && array['anon', 'authenticated', 'public']::name[]
				  and tablename <> 'other_notes'
				""").query(String.class).list();
		assertThat(left).as("anon·authenticated에 열린 정책").isEmpty();
	}

	@Test
	void anonAndAuthenticatedHaveNoTableOrSequenceRights() {
		var open = admin.sql("""
				select r.rolname || ' ' || c.relname from pg_class c
				join pg_namespace n on n.oid = c.relnamespace and n.nspname = 'public'
				cross join pg_roles r
				where r.rolname in ('anon', 'authenticated') and c.relkind in ('r', 'p', 'v', 'm', 'S')
				  and c.relowner = 'migrator'::regrole
				  and (case when c.relkind = 'S' then has_sequence_privilege(r.oid, c.oid, 'USAGE,SELECT,UPDATE')
				            else has_table_privilege(r.oid, c.oid, 'SELECT,INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER') end)
				""").query(String.class).list();
		assertThat(open).as("권한이 남은 표·시퀀스").isEmpty();
	}

	@Test
	void signedInUserCannotReadOrChangeKeyTables() throws SQLException {
		for (String table : KEY_TABLES) {
			String column = admin.sql("""
					select column_name from information_schema.columns
					where table_schema = 'public' and table_name = :t order by ordinal_position limit 1
					""").param("t", table).query(String.class).single();
			for (String sql : List.of(
					"select * from " + table + " limit 1",
					"insert into " + table + " default values",
					"update " + table + " set " + column + " = " + column,
					"delete from " + table)) {
				assertThatThrownBy(() -> asSignedInUser(sql)).as(sql).hasMessageContaining("permission denied");
			}
		}
	}

	@Test
	void rowLevelSecurityStaysOnAndAloneStillDeniesEverything() throws SQLException {
		var off = admin.sql("""
				select c.relname from pg_class c join pg_namespace n on n.oid = c.relnamespace and n.nspname = 'public'
				where c.relkind in ('r', 'p') and not c.relrowsecurity and c.relowner = 'migrator'::regrole
				""").query(String.class).list();
		assertThat(off).as("RLS가 꺼진 우리 표").isEmpty();

		// 누가 나중에 권한을 다시 주더라도 정책이 없으니 자기 줄조차 보이지 않는다
		admin.sql("grant select on users to authenticated").update();
		try (Connection c = pg.getPostgresDatabase().getConnection(); var st = c.createStatement()) {
			c.setAutoCommit(false);
			st.execute("set local role authenticated");
			st.execute("set local request.jwt.claim.sub = '" + USER + "'");
			try (var rs = st.executeQuery("select count(*) from users")) {
				rs.next();
				assertThat(rs.getInt(1)).isZero();
			}
			c.rollback();
		} finally {
			admin.sql("revoke select on users from authenticated").update();
		}
	}

	/** 마이그레이션 역할이 나중에 만드는 표·시퀀스도 두 역할에 열리지 않는다 (Supabase 기본 권한을 이 역할·이 스키마에서 거둠) */
	@Test
	void tablesCreatedLaterAreClosedToo() throws SQLException {
		var migrator = JdbcClient.create(pg.getDatabase("migrator", "postgres"));
		migrator.sql("create table later_table (id int); create sequence later_seq").update();
		try {
			assertThatThrownBy(() -> asSignedInUser("select * from later_table")).hasMessageContaining("permission denied");
			assertThatThrownBy(() -> asSignedInUser("select nextval('later_seq')")).hasMessageContaining("permission denied");
		} finally {
			migrator.sql("drop table later_table; drop sequence later_seq").update();
		}
	}

	/** V36은 함수 기본 권한(모든 스키마에 걸리는 것)을 바꾸지 않는다 */
	@Test
	void functionDefaultsAreNotChanged() {
		assertThat(admin.sql("""
				select count(*) from pg_default_acl where defaclobjtype = 'f' and defaclnamespace = 0
				""").query(Integer.class).single()).isZero();
	}

	/** V36 다음 마이그레이션이 anon·authenticated에 정책이나 권한을 다시 열면 실패한다 */
	@Test
	void laterMigrationsDoNotReopenAccess() throws IOException {
		Path dir = Path.of(System.getProperty("adcheck.repoRoot"), "backend/src/main/resources/db/migration");
		Pattern version = Pattern.compile("^V(\\d+)__.*\\.sql$");
		Pattern reopen = Pattern.compile("(?is)create\\s+policy|grant\\s+[^;]*\\bto\\s+[^;]*\\b(anon|authenticated|public)\\b");
		try (Stream<Path> files = Files.list(dir)) {
			var bad = files.filter(p -> {
				Matcher m = version.matcher(p.getFileName().toString());
				return m.matches() && Integer.parseInt(m.group(1)) > 36;
			}).filter(p -> {
				try {
					return reopen.matcher(Files.readString(p)).find();
				} catch (IOException e) {
					throw new IllegalStateException(e);
				}
			}).map(p -> p.getFileName().toString()).toList();
			assertThat(bad).as("V36 뒤에 정책·권한을 여는 마이그레이션 (화면은 DB에 직접 붙지 않는다)").isEmpty();
		}
	}

	private static void asSignedInUser(String sql) throws SQLException {
		try (Connection c = pg.getPostgresDatabase().getConnection(); var st = c.createStatement()) {
			c.setAutoCommit(false);
			try {
				st.execute("set local role authenticated");
				st.execute("set local request.jwt.claim.sub = '" + USER + "'");
				st.execute(sql);
			} finally {
				c.rollback();
			}
		}
	}
}
