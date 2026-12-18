package app.adcheck.platform.job;

import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import org.springframework.transaction.support.TransactionOperations;

import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.shared.application.port.OutputCredits;
import app.adcheck.shared.domain.UserId;
import app.adcheck.support.IntegrationTest;

/** 같은 작업을 두 번 처리하지 않는다 (FOR UPDATE SKIP LOCKED). */
@IntegrationTest
class JobQueueTest {

	@Autowired
	JobQueue queue;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	UserScopedJdbc scoped;

	/** queue가 가져가 돌리는 중인 작업 (마지막 생존 신호가 lockedAgo 전) */
	private Job runningJob(String email, String lockedAgo) {
		UserId user = new UserId(UUID.randomUUID());
		jdbc.sql("insert into users (id, email) values (:id, :email)").param("id", user.value()).param("email", email).update();
		UUID id = queue.enqueue(user, null, JobKind.PAGE, null);
		return jdbc.sql("""
				update jobs set status = 'RUNNING', attempts = 1, owner = :owner, claim_token = gen_random_uuid(),
				    locked_at = now() - cast(:ago as interval)
				where id = :id returning *
				""").param("owner", queue.owner()).param("ago", lockedAgo).param("id", id).query(JobQueue::map).single();
	}

	private Job stale(JobQueue by, UUID id) {
		return by.takeStale(Duration.ofMinutes(5)).stream().filter(j -> j.id().equals(id)).findFirst().orElseThrow();
	}

	private String status(UUID id) {
		return jdbc.sql("select status from jobs where id = :id").param("id", id).query(String.class).single();
	}

	/**
	 * 다른 서버(B)가 멈춘 작업을 회수한 뒤 원래 서버(A)가 늦게 끝내도 상태를 덮어쓰지 않는다.
	 * 전에는 A의 done이 "where id = ?"만 보고 DONE으로 덮어써, 사용자가 결과물도 받고 크레딧도 돌려받았다
	 */
	@Test
	void lateFinishAfterAnotherServerReclaimedChangesNothing() {
		JobQueue b = new JobQueue(jdbc, scoped);
		Job failed = runningJob("late-a@test", "10 minutes");
		assertThat(b.fail(stale(b, failed.id()), "처리가 멈췄습니다", null)).isTrue();
		assertThat(queue.done(failed, "{}")).isFalse();
		assertThat(status(failed.id())).isEqualTo("FAILED");

		Job retried = runningJob("late-b@test", "10 minutes");
		assertThat(b.retryLater(stale(b, retried.id()), "처리가 멈춰 다시 시도합니다", Duration.ZERO)).isTrue();
		// A가 늦게 끝내거나 실패해도, 다시 대기열에 들어간 작업을 바꾸지 않는다
		assertThat(queue.done(retried, "{}")).isFalse();
		assertThat(queue.fail(retried, "오류", null)).isFalse();
		assertThat(queue.retryLater(retried, "오류", Duration.ZERO)).isFalse();
		queue.progress(retried, "WRITE");
		assertThat(status(retried.id())).isEqualTo("QUEUED");
		assertThat(jdbc.sql("select progress is null from jobs where id = :id").param("id", retried.id()).query(Boolean.class).single()).isTrue();
	}

	/**
	 * 회수한 직후 아직 RUNNING일 때도, 원래 처리(A)는 완료·실패·진행을 적지 못한다 (표가 바뀌었다).
	 * 같은 서버의 회수 주기가 자기 작업을 회수한 경우도 같다: 서버 번호(owner)가 같아도 표가 다르다
	 */
	@Test
	void reclaimedJobStillRunningRejectsTheOldClaim() {
		Job old = runningJob("late-c@test", "10 minutes");
		Job again = stale(queue, old.id());
		assertThat(again.token()).isNotEqualTo(old.token());
		assertThat(queue.done(old, "{}")).isFalse();
		assertThat(queue.fail(old, "오류", null)).isFalse();
		assertThat(queue.heartbeat(old)).isFalse();
		queue.progress(old, "WRITE");
		assertThat(status(old.id())).isEqualTo("RUNNING");
		assertThat(jdbc.sql("select progress is null from jobs where id = :id").param("id", old.id()).query(Boolean.class).single()).isTrue();
		assertThat(queue.done(again, "{}")).isTrue();
	}

	/**
	 * 생존 신호는 지금 돌리는 작업만 갱신한다. 전에는 이 서버가 가진 RUNNING 작업을 모두 갱신해,
	 * 회수해 놓고 정리하지 못한 작업까지 살려 두어 다른 서버가 영영 회수하지 못했다
	 */
	@Test
	void heartbeatKeepsOnlyTheRunningJobAlive() {
		Job running = runningJob("beat-a@test", "10 minutes");
		Job leftover = runningJob("beat-b@test", "10 minutes");
		assertThat(queue.heartbeat(running)).isTrue();
		JobQueue b = new JobQueue(jdbc, scoped);
		assertThat(b.takeStale(Duration.ofMinutes(5))).extracting(Job::id).contains(leftover.id()).doesNotContain(running.id());
	}

	/** 이미 끝난 작업은 회수되지 않는다 (다시 돌거나 크레딧을 돌려받지 않는다) */
	@Test
	void finishedJobIsNeverReclaimed() {
		JobQueue b = new JobQueue(jdbc, scoped);
		Job job = runningJob("finished@test", "10 minutes");
		assertThat(queue.done(job, "{}")).isTrue();
		assertThat(b.takeStale(Duration.ZERO)).extracting(Job::id).doesNotContain(job.id());
		assertThat(status(job.id())).isEqualTo("DONE");
	}

	/**
	 * 살아 있는 서버의 작업은 한 단계가 오래 걸려도 회수되지 않는다: 도는 동안 따로 생존 신호를 보낸다.
	 * 전에는 단계를 알릴 때만 신호를 갱신해, 긴 AI 호출 중인 작업을 다른 서버가 가져가 두 번 돌렸다
	 */
	@Test
	void liveServerKeepsItsLongRunningJob() {
		jdbc.sql("delete from jobs").update();
		UserId user = new UserId(UUID.randomUUID());
		jdbc.sql("insert into users (id, email) values (:id, 'live@test')").param("id", user.value()).update();
		UUID id = queue.enqueue(user, null, JobKind.PAGE, null);
		JobQueue other = new JobQueue(jdbc, scoped);
		List<Job> reclaimed = new ArrayList<>();
		JobHandler slow = new JobHandler() {
			public JobKind kind() {
				return JobKind.PAGE;
			}

			public String handle(Job job) {
				// 한 단계(예: 느린 AI)가 오래 걸려 마지막 신호가 10분 전인 상태
				jdbc.sql("update jobs set locked_at = now() - interval '10 minutes' where id = :id").param("id", job.id()).update();
				long until = System.nanoTime() + Duration.ofSeconds(5).toNanos();
				while (System.nanoTime() < until && jdbc.sql("select locked_at < now() - interval '1 minute' from jobs where id = :id")
						.param("id", job.id()).query(Boolean.class).single()) {
					Thread.onSpinWait();
				}
				reclaimed.addAll(other.takeStale(JobWorker.STALE_AFTER));
				return "{}";
			}
		};
		var props = new AdcheckProperties(null, null, null, null, null, null, null,
				new AdcheckProperties.Worker(true, Duration.ofSeconds(2)), null);
		var worker = new JobWorker(queue, List.of(slow), props, mock(OutputCredits.class), TransactionOperations.withoutTransaction(),
				Duration.ofMillis(50));
		assertThat(worker.runOnce()).isTrue();
		assertThat(reclaimed).isEmpty();
		assertThat(status(id)).isEqualTo("DONE");
	}

	@Test
	void progressKeepsUnknownStageName() {
		UserId user = new UserId(UUID.randomUUID());
		jdbc.sql("insert into users (id, email) values (:id, 'stage@test')").param("id", user.value()).update();
		UUID id = queue.enqueue(user, null, JobKind.GENERATE, null);
		Job running = jdbc.sql("update jobs set status = 'RUNNING', claim_token = gen_random_uuid() where id = :id returning *")
				.param("id", id).query(JobQueue::map).single();
		queue.progress(running, "OTHER_MODULE_STAGE");
		Job job = jdbc.sql("select * from jobs where id = :id").param("id", id).query(JobQueue::map).single();
		assertThat(job.stage()).isEqualTo("OTHER_MODULE_STAGE");
	}

	/** 종료 중에 가져온 작업을 되돌리면 대기로 돌아가고, 돌리지 않은 시도는 세지 않는다. 다른 상태는 바꾸지 않는다 */
	@Test
	void releasePutsAClaimedJobBackWithoutCountingTheAttempt() {
		UserId user = new UserId(UUID.randomUUID());
		jdbc.sql("insert into users (id, email) values (:id, 'release@test')").param("id", user.value()).update();
		UUID id = queue.enqueue(user, null, JobKind.GENERATE, null);
		Job running = jdbc.sql("update jobs set status = 'RUNNING', attempts = 1, locked_at = now(), claim_token = gen_random_uuid() where id = :id returning *")
				.param("id", id).query(JobQueue::map).single();
		queue.release(running);
		Job job = jdbc.sql("select * from jobs where id = :id").param("id", id).query(JobQueue::map).single();
		assertThat(job.status()).isEqualTo(JobStatus.QUEUED);
		assertThat(job.attempts()).isZero();
		assertThat(jdbc.sql("select locked_at is null and run_after <= now() from jobs where id = :id").param("id", id)
				.query(Boolean.class).single()).isTrue();

		jdbc.sql("update jobs set status = 'DONE' where id = :id").param("id", id).update();
		queue.release(running);
		assertThat(jdbc.sql("select status from jobs where id = :id").param("id", id).query(String.class).single()).isEqualTo("DONE");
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
						queue.done(job.get(), null);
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
