package app.adcheck.platform.job;

import app.adcheck.shared.domain.JobKind;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import app.adcheck.shared.domain.UserId;
import app.adcheck.support.IntegrationTest;

/** 같은 작업을 두 번 처리하지 않는다 (FOR UPDATE SKIP LOCKED). */
@IntegrationTest
class JobQueueTest {

	@Autowired
	JobQueue queue;

	@Autowired
	JdbcClient jdbc;

	@Test
	void progressKeepsUnknownStageName() {
		UserId user = new UserId(UUID.randomUUID());
		jdbc.sql("insert into users (id, email) values (:id, 'stage@test')").param("id", user.value()).update();
		UUID id = queue.enqueue(user, null, JobKind.GENERATE, null);
		jdbc.sql("update jobs set status = 'RUNNING' where id = :id").param("id", id).update();
		queue.progress(id, "OTHER_MODULE_STAGE");
		Job job = jdbc.sql("select * from jobs where id = :id").param("id", id).query(JobQueue::map).single();
		assertThat(job.stage()).isEqualTo("OTHER_MODULE_STAGE");
	}

	@Test
	void concurrentWorkersNeverClaimTheSameJob() throws Exception {
		jdbc.sql("delete from jobs").update();
		UserId user = new UserId(UUID.randomUUID());
		jdbc.sql("insert into users (id, email) values (:id, 'q@test')").param("id", user.value()).update();
		int total = 40;
		for (int i = 0; i < total; i++) queue.enqueue(user, null, JobKind.GENERATE, null);

		Set<UUID> claimed = ConcurrentHashMap.newKeySet();
		AtomicInteger duplicates = new AtomicInteger();
		int workers = 8;
		var start = new CountDownLatch(1);
		try (var pool = Executors.newFixedThreadPool(workers)) {
			for (int w = 0; w < workers; w++) {
				pool.submit(() -> {
					start.await();
					while (true) {
						var job = queue.claim();
						if (job.isEmpty()) break;
						if (!claimed.add(job.get().id())) duplicates.incrementAndGet();
						queue.done(job.get().id(), null);
					}
					return null;
				});
			}
			start.countDown();
		}
		assertThat(duplicates).hasValue(0);
		assertThat(claimed).hasSize(total);
	}
}
