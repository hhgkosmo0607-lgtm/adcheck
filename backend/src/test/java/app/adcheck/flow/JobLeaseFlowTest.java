package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.domain.Page;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.JobLeaseLost;
import app.adcheck.shared.domain.UserId;
import app.adcheck.support.ApiTest;
import app.adcheck.support.IntegrationTest;

/**
 * 다른 서버가 회수해 간 작업은 결과를 저장하지 못한다 (docs/deploy.md 7장).
 * 전에는 회수당한 서버가 늦게 깨어나 글을 "완성"으로 저장해, 회수한 쪽이 실패 처리·환급한 뒤에도 결과물이 남았다
 * (사용자가 결과물과 환급을 함께 받거나, 회수한 쪽이 다시 만든 글을 덮어썼다). 광고 결과는 UnitOfWork로 저장해 같은 확인을 거친다.
 */
@IntegrationTest
class JobLeaseFlowTest extends ApiTest {

	@Autowired
	JdbcClient jdbc;
	@Autowired
	PageStore pages;
	@Autowired
	UnitOfWork work;

	@Test
	void reclaimedJobCannotSaveResults() throws Exception {
		User u = newUser();
		String product = createProduct(u, "회수된 작업");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		UUID pageId = UUID.fromString(json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString());
		UUID jobId = jdbc.sql("select id from jobs where payload->>'pageId' = :p").param("p", pageId.toString()).query(UUID.class).single();
		UUID old = jdbc.sql("update jobs set status = 'RUNNING', claim_token = gen_random_uuid() where id = :id returning claim_token")
				.param("id", jobId).query(UUID.class).single();
		// 다른 서버가 회수했다 (표가 바뀌었다)
		UUID now = jdbc.sql("update jobs set claim_token = gen_random_uuid() where id = :id returning claim_token")
				.param("id", jobId).query(UUID.class).single();
		UserId user = new UserId(u.id());
		Page page = pages.find(user, pageId).orElseThrow();
		try {
			assertThatThrownBy(() -> ScopedValue.where(JobLease.CURRENT, new JobLease(jobId, old))
					.call(() -> pages.save(user, page.failed("늦게 깨어난 서버")))).isInstanceOf(JobLeaseLost.class);
			assertThat(pages.find(user, pageId).orElseThrow().error()).isNull();

			var ran = new AtomicBoolean();
			assertThatThrownBy(() -> ScopedValue.where(JobLease.CURRENT, new JobLease(jobId, old))
					.call(() -> work.locked(user, "lease-test", () -> ran.getAndSet(true)))).isInstanceOf(JobLeaseLost.class);
			assertThat(ran).isFalse();

			// 지금 표를 가진 처리는 저장한다. 작업 밖(회수 주기의 실패 뒤처리 등)도 그대로 저장한다
			assertThat(ScopedValue.where(JobLease.CURRENT, new JobLease(jobId, now))
					.call(() -> pages.save(user, page.failed("지금 표")))).isTrue();
			assertThat(ScopedValue.where(JobLease.CURRENT, new JobLease(jobId, now))
					.call(() -> work.locked(user, "lease-test", () -> ran.getAndSet(true)))).isFalse();
			assertThat(ran).isTrue();
			assertThat(pages.save(user, page.failed("작업 밖"))).isTrue();
			assertThat(pages.find(user, pageId).orElseThrow().error()).isEqualTo("작업 밖");
		} finally {
			// 대기열은 모든 테스트가 같이 쓰므로 끝낸다
			jdbc.sql("update jobs set status = 'DONE' where id = :id").param("id", jobId).update();
		}
	}
}
