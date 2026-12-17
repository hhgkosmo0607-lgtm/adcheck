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
 * 작업 처리기는 모든 사용자의 작업을 꺼내야 하므로 claim/상태 변경은 사용자 조건 없이 작업 ID로만 한다.
 */
@Component
public class JobQueue {

	private final JdbcClient jdbc;
	private final UserScopedJdbc scoped;

	public JobQueue(JdbcClient jdbc, UserScopedJdbc scoped) {
		this.jdbc = jdbc;
		this.scoped = scoped;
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
				    progress = null, error = null
				where id = (
				    select id from jobs
				    where status = 'QUEUED' and run_after <= now()
				    order by created_at
				    for update skip locked
				    limit 1)
				returning *
				""").query(JobQueue::map).optional();
	}

	/** 진행 단계 기록. 처리 중이라는 생존 신호(locked_at)도 같이 갱신한다. */
	public void progress(UUID jobId, String stage) {
		jdbc.sql("update jobs set progress = :stage, locked_at = now(), updated_at = now() where id = :id and status = 'RUNNING'")
				.param("stage", stage).param("id", jobId).update();
	}

	public void done(UUID jobId, String payload) {
		jdbc.sql("""
				update jobs set status = 'DONE', locked_at = null, updated_at = now(),
				    payload = payload || cast(:payload as jsonb)
				where id = :id
				""").param("payload", payload == null ? "{}" : payload).param("id", jobId).update();
	}

	public void fail(UUID jobId, String error, String payload) {
		jdbc.sql("""
				update jobs set status = 'FAILED', error = :error, locked_at = null, updated_at = now(),
				    payload = payload || cast(:payload as jsonb)
				where id = :id
				""").param("error", error).param("payload", payload == null ? "{}" : payload).param("id", jobId)
				.update();
	}

	/** 일시적 오류: 잠시 뒤 다시 대기열로. */
	public void retryLater(UUID jobId, String error, Duration delay) {
		jdbc.sql("""
				update jobs set status = 'QUEUED', error = :error, locked_at = null, updated_at = now(),
				    run_after = now() + make_interval(secs => :secs)
				where id = :id
				""").param("error", error).param("secs", delay.toSeconds()).param("id", jobId).update();
	}

	/** 종료가 시작돼 돌리지 않은 작업을 대기로 되돌린다. 돌리지 않은 시도는 세지 않는다. 가져간 상태(RUNNING)일 때만 바꾼다 */
	public void release(UUID jobId) {
		jdbc.sql("""
				update jobs set status = 'QUEUED', locked_at = null, updated_at = now(), attempts = greatest(attempts - 1, 0)
				where id = :id and status = 'RUNNING'
				""").param("id", jobId).update();
	}

	/** 시간이 지나야 되는 작업: 시도 횟수를 되돌리고 delay 뒤 다시 대기열로. 미룬 횟수는 payload.deferrals에 센다. */
	public void defer(UUID jobId, String reason, Duration delay) {
		jdbc.sql("""
				update jobs set status = 'QUEUED', error = :error, locked_at = null, updated_at = now(),
				    attempts = greatest(attempts - 1, 0),
				    run_after = now() + make_interval(secs => :secs),
				    payload = jsonb_set(payload, '{deferrals}', to_jsonb(coalesce((payload->>'deferrals')::int, 0) + 1))
				where id = :id
				""").param("error", reason).param("secs", delay.toSeconds()).param("id", jobId).update();
	}

	/**
	 * 생존 신호가 끊긴 작업을 가져간다. 다른 서버가 같은 작업을 동시에 가져가지 않게 SKIP LOCKED로 잠그고,
	 * 가져간 표시로 locked_at을 지금으로 바꾼다. 되살릴지 실패 처리할지는 작업 처리기가 정한다.
	 */
	@Transactional
	public List<Job> takeStale(Duration olderThan) {
		return jdbc.sql("""
				update jobs set locked_at = now(), updated_at = now()
				where id in (
				    select id from jobs
				    where status = 'RUNNING' and locked_at < now() - make_interval(secs => :secs)
				    for update skip locked)
				returning *
				""").param("secs", olderThan.toSeconds()).query(JobQueue::map).list();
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
				rs.getString("payload"), stage, rs.getString("error"));
	}
}
