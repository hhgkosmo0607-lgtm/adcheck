package app.adcheck.platform.common;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.JobLeaseLost;

/**
 * 작업 안에서 결과를 저장하기 전에, 그 작업을 아직 이 처리가 가졌는지 DB에서 확인한다.
 * 호출하는 쪽 트랜잭션 안에서 작업 줄을 잠그므로, 저장이 끝날 때까지 다른 서버가 회수하지 못한다
 * (회수는 잠금이 풀린 뒤 표를 바꾸고, 그 뒤의 저장은 여기서 막힌다). 작업 밖이면 아무것도 하지 않는다.
 */
@Component
public class JobLeases {

	private final JdbcClient jdbc;

	public JobLeases(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** 지금 작업의 표가 맞지 않으면 JobLeaseLost. 트랜잭션 안에서 부른다 */
	public void hold() {
		var lease = JobLease.current();
		if (lease.isEmpty()) return;
		boolean mine = jdbc.sql("select 1 from jobs where id = :id and status = 'RUNNING' and claim_token = :token for update")
				.param("id", lease.get().jobId()).param("token", lease.get().token()).query(Integer.class).optional().isPresent();
		if (!mine) throw new JobLeaseLost(lease.get());
	}
}
