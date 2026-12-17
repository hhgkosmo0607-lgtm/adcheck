package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;

/**
 * docs/deploy.md 6장 "되살리기"의 SQL을 문서에서 그대로 꺼내, V1부터 끝까지 적용한 DB에서 순서대로 돌린다.
 * 되살린 뒤 서버가 켜져도 게시·광고 만들기가 멈춰 있고 자동 게시가 꺼져 있는지,
 * 이미 올라간 게시만 닫히고 나머지는 원래 실행 시각으로 돌아오는지, 자동 게시가 원래대로 켜지는지 본다.
 */
class RestoreRunbookTest {

	static EmbeddedPostgres pg;
	static JdbcClient db;
	static String doc;

	@BeforeAll
	static void database() throws IOException {
		pg = EmbeddedPostgres.builder().start();
		Flyway.configure().dataSource(pg.getPostgresDatabase()).locations("classpath:db/migration").load().migrate();
		db = JdbcClient.create(pg.getPostgresDatabase());
		doc = Files.readString(Path.of(System.getProperty("adcheck.repoRoot"), "docs/deploy.md"));
	}

	@AfterAll
	static void stop() throws IOException {
		pg.close();
	}

	@Test
	void restoreHoldsPostingChecksThenRestoresOriginalTimes() {
		UUID user = UUID.randomUUID(), brand = UUID.randomUUID(), autoAccount = UUID.randomUUID(), manualAccount = UUID.randomUUID();
		UUID request = UUID.randomUUID(), postedContent = UUID.randomUUID(), waitingContent = UUID.randomUUID();
		UUID postedPost = UUID.randomUUID(), waitingPost = UUID.randomUUID();
		UUID postedJob = UUID.randomUUID(), deferredJob = UUID.randomUUID(), generateJob = UUID.randomUUID(), pageJob = UUID.randomUUID();
		UUID otherBrand = UUID.randomUUID();
		var v = Map.of("u", user, "b", brand, "b2", otherBrand, "a", autoAccount, "m", manualAccount, "r", request);
		db.sql("insert into users(id, email) values(:u, 'restore@test.local')").params(v).update();
		db.sql("insert into brands(id, user_id, name) values(:b, :u, '되살리기'), (:b2, :u, '수동 게시')").params(v).update();
		db.sql("""
				insert into ig_accounts(id, user_id, brand_id, ig_user_id, username, status, auto_publish)
				values (:a, :u, :b, 'auto', 'auto', 'CONNECTED', true), (:m, :u, :b2, 'manual', 'manual', 'CONNECTED', false)
				""").params(v).update();
		db.sql("insert into requests(id, user_id, brand_id, raw_text, status) values(:r, :u, :b, '', 'SUBMITTED')").params(v).update();
		db.sql("insert into contents(id, user_id, request_id, version) values(:c1, :u, :r, 1), (:c2, :u, :r, 2)").params(v)
				.param("c1", postedContent).param("c2", waitingContent).update();
		db.sql("insert into posts(id, user_id, content_id, ig_account_id, status) values(:p1, :u, :c1, :a, 'QUEUED'), (:p2, :u, :c2, :a, 'QUEUED')")
				.params(v).param("p1", postedPost).param("p2", waitingPost).param("c1", postedContent).param("c2", waitingContent).update();
		// 백업 뒤에 이미 올라간 게시 / 인스타 한도로 한 시간 미룬 게시 / 돌던 광고 만들기 / 블로그 글
		insertJob(postedJob, user, request, "PUBLISH", "QUEUED", 0, "now() - interval '1 minute'", Map.of("postId", postedPost));
		insertJob(deferredJob, user, request, "PUBLISH", "QUEUED", 1, "now() + interval '1 hour'", Map.of("postId", waitingPost));
		insertJob(generateJob, user, request, "GENERATE", "RUNNING", 1, "now() - interval '5 minutes'", Map.of());
		insertJob(pageJob, user, request, "PAGE", "QUEUED", 0, "now() - interval '1 minute'", Map.of());
		OffsetDateTime deferredAt = runAfter(deferredJob), generateAt = runAfter(generateJob);

		run("-- 되살리기 2: 멈추기");
		// 서버가 켜져도 가져갈 수 있는 작업은 블로그 글뿐이고, 자동 게시는 꺼져 있다
		assertThat(db.sql("select id from jobs where status = 'QUEUED' and run_after <= now()").query(UUID.class).list())
				.containsExactly(pageJob);
		assertThat(db.sql("select count(*) from ig_accounts where auto_publish").query(Integer.class).single()).isZero();
		assertThat(db.sql(block("-- 되살리기 3: 보기")).query().listOfRows()).hasSize(3);

		// 이미 올라간 게시만 적는다
		db.sql(line("insert into restore_already_posted values ('<post_id>');").replace("<post_id>", postedPost.toString())).update();
		run("-- 되살리기 5: 이미 올라간 게시 닫기");
		assertThat(status("posts", postedPost)).isEqualTo("PUBLISHED");
		assertThat(status("jobs", postedJob)).isEqualTo("DONE");
		assertThat(status("posts", waitingPost)).isEqualTo("QUEUED");

		run("-- 되살리기 6: 다시 열기");
		assertThat(runAfter(deferredJob)).as("미룬 게시는 원래 시각 그대로").isEqualTo(deferredAt);
		assertThat(runAfter(generateJob)).isEqualTo(generateAt);
		assertThat(status("jobs", generateJob)).isEqualTo("QUEUED");
		assertThat(db.sql("select attempts from jobs where id = :id").param("id", generateJob).query(Integer.class).single())
				.as("끊긴 시도는 세지 않는다").isZero();
		assertThat(status("jobs", postedJob)).isEqualTo("DONE");
		assertThat(db.sql("select count(*) from ig_accounts where auto_publish").query(Integer.class).single())
				.as("광고 만들기가 끝날 때까지 자동 게시는 꺼져 있다").isZero();

		assertThat(db.sql(block("-- 되살리기 7: 기다리기")).query(Integer.class).single()).isEqualTo(1);
		db.sql("update jobs set status = 'DONE' where id = :id").param("id", generateJob).update();
		assertThat(db.sql(block("-- 되살리기 7: 기다리기")).query(Integer.class).single()).isZero();

		List<Integer> left = new ArrayList<>();
		for (String sql : block("-- 되살리기 8: 마치기").split(";")) {
			if (sql.isBlank()) continue;
			if (sql.strip().startsWith("select")) left.add(db.sql(sql).query(Integer.class).single());
			else db.sql(sql).update();
		}
		assertThat(left).containsExactly(0);
		assertThat(db.sql("select id from ig_accounts where auto_publish").query(UUID.class).list()).containsExactly(autoAccount);
		assertThat(db.sql("select count(*) from pg_class where relname like 'restore\\_%'").query(Integer.class).single()).isZero();
	}

	private static void insertJob(UUID id, UUID user, UUID request, String kind, String status, int attempts, String runAfter,
			Map<String, UUID> payload) {
		String json = payload.isEmpty() ? "{}" : "{\"postId\":\"" + payload.get("postId") + "\"}";
		db.sql("insert into jobs(id, user_id, request_id, kind, status, attempts, payload, run_after, locked_at) "
				+ "values(:id, :u, :r, :k, :s, :n, cast(:p as jsonb), " + runAfter + ", case when :s = 'RUNNING' then now() end)")
				.param("id", id).param("u", user).param("r", request).param("k", kind).param("s", status).param("n", attempts)
				.param("p", json).update();
	}

	private static OffsetDateTime runAfter(UUID job) {
		return db.sql("select run_after from jobs where id = :id").param("id", job).query(OffsetDateTime.class).single();
	}

	private static String status(String table, UUID id) {
		return db.sql("select status from " + table + " where id = :id").param("id", id).query(String.class).single();
	}

	private static void run(String marker) {
		for (String sql : block(marker).split(";")) {
			if (!sql.isBlank()) db.sql(sql).update();
		}
	}

	/** 문서에서 marker 줄로 시작하는 sql 블록 (``` 앞까지, 들여쓰기 뺌) */
	static String block(String marker) {
		int at = doc.indexOf(marker);
		assertThat(at).as("docs/deploy.md에 '" + marker + "' 블록").isNotNegative();
		String rest = doc.substring(at + marker.length());
		return rest.substring(0, rest.indexOf("```")).lines().map(String::strip).reduce("", (a, b) -> a + "\n" + b);
	}

	static String line(String text) {
		assertThat(doc).as("docs/deploy.md에 '" + text + "'").contains(text);
		return text;
	}
}
