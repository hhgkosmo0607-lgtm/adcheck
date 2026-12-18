package app.adcheck.shared.domain;

/**
 * 다른 서버가 이 작업을 회수해 가서 결과를 저장하지 못했다. 작업 처리기는 이 작업에 아무것도 적지 않는다
 * (완료·실패·환급은 회수한 서버가 정한다).
 */
public class JobLeaseLost extends RuntimeException {

	public JobLeaseLost(JobLease lease) {
		super("다른 서버가 회수한 작업입니다 id=" + lease.jobId());
	}
}
