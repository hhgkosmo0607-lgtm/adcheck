package app.adcheck.shared.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * 지금 돌리는 작업과 그 작업을 가져간 표. 작업 처리기가 처리하는 동안만 잡혀 있다.
 * 결과를 저장하는 쪽(UnitOfWork, 글 저장)은 이 표가 아직 맞는지 DB에서 확인하고, 다른 서버가 회수해 갔으면 JobLeaseLost를 던진다.
 */
public record JobLease(UUID jobId, UUID token) {

	public static final ScopedValue<JobLease> CURRENT = ScopedValue.newInstance();

	/** 지금 범위의 작업. 작업 밖(요청·회수 주기)이면 빈 값 */
	public static Optional<JobLease> current() {
		return CURRENT.isBound() ? Optional.of(CURRENT.get()) : Optional.empty();
	}
}
