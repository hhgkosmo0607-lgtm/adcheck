package app.adcheck.platform.job;

import java.util.Optional;

import app.adcheck.shared.domain.JobKind;
/** 작업 종류별 처리기. 결과 JSON(작업 payload에 합쳐짐)을 돌려준다. */
public interface JobHandler {

	JobKind kind();

	String handle(Job job);

	/**
	 * 예상하지 못한 오류가 났을 때 다시 해도 안전한지.
	 * 인스타 게시처럼 바깥에 결과가 남는 작업은 false: 이전 시도가 이미 게시됐을 수 있어 자동으로 다시 하면 두 번 올라간다.
	 */
	default boolean retryable() {
		return true;
	}

	/**
	 * 회수한 작업이 멈추기 전에 결과를 이미 저장했으면 완료 JSON. 시도 횟수를 다 쓴 작업을 실패·환급하기 전에 본다
	 * (결과를 저장한 직후 서버가 꺼진 작업에 결과물과 환급이 함께 남지 않게). 없으면 빈 값.
	 */
	default Optional<String> finishedResult(Job job) {
		return Optional.empty();
	}

	/** 재시도 없이 실패로 끝났을 때 (요청 상태 갱신 등). */
	default void onFailed(Job job, String reason) {
	}
}
