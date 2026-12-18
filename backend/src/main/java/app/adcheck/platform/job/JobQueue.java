package app.adcheck.platform.job;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;

/**
 * PostgreSQL 작업 테이블 대기열.
 * 가져갈 때 FOR UPDATE SKIP LOCKED로 "가져감" 표시를 한 번에 걸어 같은 작업을 두 번 처리하지 않는다.
 * 가져갈 때마다(회수 포함) 새 표(jobs.claim_token)를 정하고, 완료·실패·다시 시도·진행 기록·생존 신호는 그 표가 맞는 RUNNING일 때만 바꾼다.
 * 그래서 멈춘 작업을 다른 서버(또는 같은 서버의 회수 주기)가 회수한 뒤 원래 처리가 늦게 끝내도 상태를 덮어쓰지 않는다.
 * 처리기의 결과 저장도 같은 표로 막는다 (JobLease, platform/common/JobLeases).
 * 작업 처리기는 모든 사용자의 작업을 꺼내야 하므로 claim/상태 변경은 사용자 조건 없이 작업 ID로만 한다.
 */
@Component
public class JobQueue {

	private final JdbcClient jdbc;
	private final UserScopedJdbc scoped;
	/** 이 서버의 번호. 뜰 때마다 새로 정한다 */
	private final UUID owner = UUID.randomUUID();

	public JobQueue(JdbcClient jdbc, UserScopedJdbc scoped) {
		this.jdbc = jdbc;
		this.scoped = scoped;
	}

	UUID owner() {
		return owner;
	}

	public UUID enqueue(UserId user, UUID requestId, JobKind kind, String payload) {
		try {
			return scoped.sql(user, """
					insert into jobs (user_id, request_id, kind, status, payload)
					values (:userId, :requestId, :kind, 'QUEUED', cast(:payload as jsonb)) returning id
					""").param("requestId", requestId).param("kind", kind.name())
					.param("payload", payload == null ? "{}" : payload).query(UUID.class).single();
		} catch (DuplicateKeyException e) {
			if (kind == JobKind.GENERATE && String.valueOf(e.getMostSpecificCause().getMessage()).contains("jobs_one_active_generate")) {
				throw new ConflictException("이미 만들고 있습니다");
			}
			throw e;
		}
	}

	@Transactional
	public Optional<Job> claim() {
		return jdbc.sql("""
				update jobs set status = 'RUNNING', attempts = attempts + 1, locked_at = now(), updated_at = now(),
				    progress = null, error = null, owner = :owner, claim_token = gen_random_uuid()
				where id = (
				    select id from jobs
				    where status = 'QUEUED' and run_after <= now()
				    order by created_at
				    for update skip locked
				    limit 1)
				returning *
				""").param("owner", owner).query(JobQueue::map).optional();
	}

	/** 진행 단계 기록. 처리 중이라는 생존 신호(locked_at)도 같이 갱신한다. */
	public void progress(Job job, String stage) {
		jdbc.sql("update jobs set progress = :stage, locked_at = now(), updated_at = now() where id = :id and status = 'RUNNING' and claim_token = :token")
				.param("stage", stage).param("id", job.id()).param("token", job.token()).update();
	}

	/** 생존 신호: 지금 돌리는 이 작업의 locked_at을 지금으로. 작업이 도는 동안 따로 1분쯤마다 부른다. @return 아직 이 표의 작업이면 true */
	public boolean heartbeat(Job job) {
		return jdbc.sql("update jobs set locked_at = now() where id = :id and status = 'RUNNING' and claim_token = :token")
				.param("id", job.id()).param("token", job.token()).update() == 1;
	}


	/** @return 이 서버가 가진 작업이라 완료로 적었으면 true. 다른 서버가 회수해 갔으면 false (아무것도 바꾸지 않는다) */
	public boolean done(Job job, String payload) {
		return jdbc.sql("""
				update jobs set status = 'DONE', locked_at = null, updated_at = now(),
				    payload = payload || cast(:payload as jsonb)
				where id = :id and status = 'RUNNING' and claim_token = :token
				""").param("payload", payload == null ? "{}" : payload).param("id", job.id()).param("token", job.token()).update() == 1;
	}

	/**
	 * 실패 뒤처리 표시(failure_handled_at)를 비운다: 뒤처리는 이 서버나 회수 주기가 한다. 작업은 표시가 채워진 채로 들어간다(V37 기본값)
	 * @return 이 서버가 가진 작업이라 실패로 적었으면 true
	 */
	public boolean fail(Job job, String error, String payload) {
		return jdbc.sql("""
				update jobs set status = 'FAILED', error = :error, locked_at = null, updated_at = now(), failure_handled_at = null,
				    payload = payload || cast(:payload as jsonb)
				where id = :id and status = 'RUNNING' and claim_token = :token
				""").param("error", error).param("payload", payload == null ? "{}" : payload).param("id", job.id())
				.param("token", job.token()).update() == 1;
	}

	/** 일시적 오류: 잠시 뒤 다시 대기열로. @return 이 서버가 가진 작업이라 되돌렸으면 true */
	public boolean retryLater(Job job, String error, Duration delay) {
		return jdbc.sql("""
				update jobs set status = 'QUEUED', error = :error, locked_at = null, updated_at = now(),
				    run_after = now() + make_interval(secs => :secs)
				where id = :id and status = 'RUNNING' and claim_token = :token
				""").param("error", error).param("secs", delay.toSeconds()).param("id", job.id()).param("token", job.token())
				.update() == 1;
	}

	/** 종료가 시작돼 돌리지 않은 작업을 대기로 되돌린다. 돌리지 않은 시도는 세지 않는다. 이 서버가 가진 RUNNING일 때만 바꾼다 */
	public boolean release(Job job) {
		return jdbc.sql("""
				update jobs set status = 'QUEUED', locked_at = null, updated_at = now(), attempts = greatest(attempts - 1, 0)
				where id = :id and status = 'RUNNING' and claim_token = :token
				""").param("id", job.id()).param("token", job.token()).update() == 1;
	}

	/** 시간이 지나야 되는 작업: 시도 횟수를 되돌리고 delay 뒤 다시 대기열로. 미룬 횟수는 payload.deferrals에 센다. */
	public boolean defer(Job job, String reason, Duration delay) {
		return jdbc.sql("""
				update jobs set status = 'QUEUED', error = :error, locked_at = null, updated_at = now(),
				    attempts = greatest(attempts - 1, 0),
				    run_after = now() + make_interval(secs => :secs),
				    payload = jsonb_set(payload, '{deferrals}', to_jsonb(coalesce((payload->>'deferrals')::int, 0) + 1))
				where id = :id and status = 'RUNNING' and claim_token = :token
				""").param("error", reason).param("secs", delay.toSeconds()).param("id", job.id()).param("token", job.token())
				.update() == 1;
	}

	/**
	 * 생존 신호가 끊긴 작업을 가져간다. 다른 서버가 같은 작업을 동시에 가져가지 않게 SKIP LOCKED로 잠그고,
	 * 표를 새로 정한다. 원래 처리가 늦게 끝내도 표가 달라 상태도 결과도 덮어쓰지 못한다.
	 * 살아 있는 서버는 도는 동안 생존 신호를 갱신하므로 그 작업은 여기 나오지 않는다. 이미 끝난 작업(RUNNING이 아님)도 나오지 않는다.
	 * 되살릴지 실패 처리할지는 작업 처리기가 정한다.
	 */
	@Transactional
	public List<Job> takeStale(Duration olderThan) {
		return jdbc.sql("""
				update jobs set locked_at = now(), updated_at = now(), owner = :owner, claim_token = gen_random_uuid()
				where id in (
				    select id from jobs
				    where status = 'RUNNING' and locked_at < now() - make_interval(secs => :secs)
				    for update skip locked)
				  and status = 'RUNNING'
				returning *
				""").param("secs", olderThan.toSeconds()).param("owner", owner).query(JobQueue::map).list();
	}

	/**
	 * 실패 뒤처리를 맡는다: 아직 하지 않았을 때만 표시하고 true. 처리기의 onFailed와 한 트랜잭션에서 불러
	 * 뒤처리가 한 번만 남게 한다 (실패를 적은 서버와 회수 주기가 동시에 해도 하나만 한다).
	 */
	public boolean markFailureHandled(UUID jobId) {
		return jdbc.sql("update jobs set failure_handled_at = now() where id = :id and status = 'FAILED' and failure_handled_at is null")
				.param("id", jobId).update() == 1;
	}

	/** 실패로 끝났는데 뒤처리(onFailed)를 하지 않은 작업 (실패를 적은 뒤 서버가 꺼진 경우). olderThan보다 오래된 것만 */
	public List<Job> failedUnhandled(Duration olderThan, int limit) {
		return jdbc.sql("""
				select * from jobs
				where status = 'FAILED' and failure_handled_at is null and updated_at < now() - make_interval(secs => :secs)
				order by updated_at
				limit :limit
				""").param("secs", olderThan.toSeconds()).param("limit", limit).query(JobQueue::map).list();
	}

	/** AI를 부르기 전에 잡아 둔 크레딧 중 기한이 지났는데 작업으로 이어지지도, 돌려주지도 않은 것 (서버가 꺼진 경우) */
	public List<CreditHold> expiredCreditHolds(int limit) {
		return jdbc.sql("""
				select user_id, job_id from credit_spends
				where held_until is not null and held_until < now() and refunded_at is null
				order by held_until
				limit :limit
				""").param("limit", limit).query((rs, row) -> new CreditHold(new UserId(rs.getObject("user_id", UUID.class)),
						rs.getObject("job_id", UUID.class))).list();
	}

	/** 잡아 둔 크레딧 한 건 (id는 credit_spends.job_id에 들어간 잡아 둔 번호) */
	public record CreditHold(UserId user, UUID id) {
	}

	/**
	 * 실패로 끝났는데 쓴 제작 크레딧을 아직 돌려주지 않은 작업 (실패 기록과 환급 사이에 서버가 꺼졌거나 환급이 실패한 경우).
	 * 크레딧을 쓰지 않은 작업(크레딧 기능 이전 작업 포함)은 credit_spends 줄이 없어 나오지 않는다.
	 */
	public List<Job> failedWithUnrefundedCredit(int limit) {
		return jdbc.sql("""
				select j.* from jobs j
				join credit_spends c on c.job_id = j.id and c.user_id = j.user_id
				where j.status = 'FAILED' and c.refunded_at is null
				order by j.updated_at
				limit :limit
				""").param("limit", limit).query(JobQueue::map).list();
	}

	public Optional<Job> latestFor(UserId user, UUID requestId, JobKind kind) {
		return scoped.sql(user, """
				select * from jobs where user_id = :userId and request_id = :requestId and kind = :kind
				order by created_at desc limit 1
				""").param("requestId", requestId).param("kind", kind.name()).query(JobQueue::map).optional();
	}

	public int countToday(UserId user, JobKind kind) {
		return scoped.sql(user, """
				select count(*) from jobs where user_id = :userId and kind = :kind
				and created_at >= date_trunc('day', now())
				""").param("kind", kind.name()).query(Integer.class).single();
	}

	static Job map(ResultSet rs, int row) throws SQLException {
		String stage = rs.getString("progress");
		return new Job(rs.getObject("id", UUID.class), new UserId(rs.getObject("user_id", UUID.class)),
				rs.getObject("request_id", UUID.class), JobKind.valueOf(rs.getString("kind")),
				JobStatus.valueOf(rs.getString("status")), rs.getInt("attempts"), rs.getInt("max_attempts"),
				rs.getString("payload"), stage, rs.getString("error"), rs.getObject("claim_token", UUID.class));
	}
}
