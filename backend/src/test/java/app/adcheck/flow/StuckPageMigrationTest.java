package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.adcheck.platform.job.JobWorker;
import app.adcheck.support.ApiTest;
import app.adcheck.support.IntegrationTest;

/**
 * V37은 이미 실패로 끝난 작업을 "뒤처리 했음"으로 채운다. 단, 글의 마지막 작업이 실패했는데 글이 아직 만드는 중이면
 * (V37 전에 실패를 적고 뒤처리 전에 서버가 꺼진 경우) 비워 두어 회수 주기가 글을 실패로 끝내게 한다.
 * 전에는 모두 채워, 이미 멈춘 글이 회수 대상에서 영영 빠졌다. V37의 그 문장을 그대로 꺼내 돌려 본다.
 */
@IntegrationTest
class StuckPageMigrationTest extends ApiTest {

	@Autowired
	JdbcClient jdbc;
	@Autowired
	JobWorker worker;

	@Test
	void v37LeavesStuckPagesForRecovery() throws Exception {
		User u = newUser();
		String product = createProduct(u, "멈춘 글");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		String stuck = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		String finished = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		UUID stuckJob = job(stuck);
		UUID finishedJob = job(finished);
		// V37 전의 모습: 작업은 실패로 적혔고(뒤처리 표시 없음), 한 글은 뒤처리 전에 서버가 꺼져 "만드는 중", 다른 글은 실패로 정리됨
		jdbc.sql("""
				update jobs set status = 'FAILED', error = '처리가 멈췄습니다', failure_handled_at = null, updated_at = now() - interval '2 minutes'
				where id in (:a, :b)
				""").param("a", stuckJob).param("b", finishedJob).update();
		jdbc.sql("update pages set status = 'RUNNING' where id = cast(:id as uuid)").param("id", stuck).update();
		jdbc.sql("update pages set status = 'FAILED', error = '처리가 멈췄습니다' where id = cast(:id as uuid)").param("id", finished).update();

		jdbc.sql(v37FailureHandledUpdate()).update();

		assertThat(handled(stuckJob)).as("만드는 중으로 남은 글의 작업은 비워 둔다").isFalse();
		assertThat(handled(finishedJob)).isTrue();
		worker.recover();
		assertThat(jdbc.sql("select status from pages where id = cast(:id as uuid)").param("id", stuck).query(String.class).single())
				.isEqualTo("FAILED");
		assertThat(handled(stuckJob)).isTrue();
	}

	/** 자료 읽기(DOCUMENT)와 게시(PUBLISH)도 대상이 아직 끝나지 않았으면 비워 둔다. 전에는 글(PAGE)만 남겼다 */
	@Test
	void v37LeavesUnfinishedDocumentsAndPostsForRecovery() throws Exception {
		User u = newUser();
		UUID product = UUID.fromString(createProduct(u, "멈춘 자료"));
		UUID brand = jdbc.sql("select brand_id from products where id = :p").param("p", product).query(UUID.class).single();
		var v = Map.<String, Object>of("u", u.id(), "b", brand, "p", product);
		UUID reading = UUID.randomUUID(), read = UUID.randomUUID();
		jdbc.sql("""
				insert into product_documents (id, user_id, brand_id, product_id, name, storage_path, status)
				values (:d1, :u, :b, :p, 'a.pdf', 'a.pdf', 'RUNNING'), (:d2, :u, :b, :p, 'b.pdf', 'b.pdf', 'FAILED')
				""").params(v).param("d1", reading).param("d2", read).update();
		UUID account = UUID.randomUUID(), request = UUID.randomUUID(), content1 = UUID.randomUUID(), content2 = UUID.randomUUID();
		UUID waiting = UUID.randomUUID(), failedPost = UUID.randomUUID();
		jdbc.sql("""
				insert into ig_accounts (id, user_id, brand_id, ig_user_id, username, status) values (:a, :u, :b, 'stuck', 'stuck', 'CONNECTED')
				""").params(v).param("a", account).update();
		jdbc.sql("insert into requests (id, user_id, brand_id, raw_text, status) values (:r, :u, :b, '', 'SUBMITTED')").params(v)
				.param("r", request).update();
		jdbc.sql("insert into contents (id, user_id, request_id, version) values (:c1, :u, :r, 1), (:c2, :u, :r, 2)").params(v)
				.param("r", request).param("c1", content1).param("c2", content2).update();
		jdbc.sql("""
				insert into posts (id, user_id, content_id, ig_account_id, status) values (:o1, :u, :c1, :a, 'QUEUED'), (:o2, :u, :c2, :a, 'FAILED')
				""").params(v).param("o1", waiting).param("o2", failedPost).param("c1", content1).param("c2", content2).param("a", account).update();
		UUID docStuck = failedJob(u, request, "DOCUMENT", "documentId", reading);
		UUID docDone = failedJob(u, request, "DOCUMENT", "documentId", read);
		UUID postStuck = failedJob(u, request, "PUBLISH", "postId", waiting);
		UUID postDone = failedJob(u, request, "PUBLISH", "postId", failedPost);

		jdbc.sql(v37FailureHandledUpdate()).update();

		assertThat(handled(docStuck)).as("읽는 중으로 남은 자료").isFalse();
		assertThat(handled(postStuck)).as("대기로 남은 게시").isFalse();
		assertThat(handled(docDone)).isTrue();
		assertThat(handled(postDone)).isTrue();
		// 대기열은 모든 테스트가 같이 쓰므로 정리한다
		jdbc.sql("update jobs set failure_handled_at = now() where id in (:a, :b)").param("a", docStuck).param("b", postStuck).update();
	}

	/**
	 * 옛 버전으로 되돌린 동안 실패한 작업(옛 코드는 뒤처리를 그 자리에서 하고 표시를 모른다)을, 다시 새 버전으로 올린 뒤 또 뒤처리하지 않는다.
	 * 전에는 그 사이 다시 만들어 끝난 글이 옛 실패의 뒤처리로 "실패"로 바뀌었다
	 */
	@Test
	void failureWrittenByTheOldVersionIsNotHandledAgain() throws Exception {
		User u = newUser();
		String product = createProduct(u, "되돌린 버전");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		String page = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		UUID oldJob = job(page);
		// 옛 코드의 실패: 표시 칸을 모르고 상태만 바꾼다. 그 뒤 다시 만들어 글은 끝났다
		jdbc.sql("update jobs set status = 'FAILED', error = '옛 실패', updated_at = now() - interval '2 minutes' where id = :id")
				.param("id", oldJob).update();
		jdbc.sql("update pages set status = 'DONE', error = null where id = cast(:id as uuid)").param("id", page).update();

		worker.recover();
		assertThat(jdbc.sql("select status from pages where id = cast(:id as uuid)").param("id", page).query(String.class).single())
				.isEqualTo("DONE");
	}

	private UUID failedJob(User u, UUID request, String kind, String key, UUID target) {
		return jdbc.sql("""
				insert into jobs (user_id, request_id, kind, status, payload, updated_at, failure_handled_at)
				values (:u, :r, :kind, 'FAILED', jsonb_build_object(cast(:key as text), cast(:target as text)), now() - interval '2 minutes', null)
				returning id
				""").param("u", u.id()).param("r", request).param("kind", kind).param("key", key).param("target", target.toString())
				.query(UUID.class).single();
	}

	private UUID job(String pageId) {
		return jdbc.sql("select id from jobs where payload->>'pageId' = :p").param("p", pageId).query(UUID.class).single();
	}

	private boolean handled(UUID jobId) {
		return jdbc.sql("select failure_handled_at is not null from jobs where id = :id").param("id", jobId).query(Boolean.class).single();
	}

	private static String v37FailureHandledUpdate() throws Exception {
		String sql = new ClassPathResource("db/migration/V37__multi_server_safety.sql").getContentAsString(StandardCharsets.UTF_8);
		var m = Pattern.compile("update jobs j set failure_handled_at = j.updated_at.*?;", Pattern.DOTALL).matcher(sql);
		assertThat(m.find()).as("V37에 실패 뒤처리 표시 문장이 있다").isTrue();
		return m.group().replaceAll(";$", "");
	}
}
