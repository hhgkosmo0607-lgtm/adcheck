package app.adcheck.platform.job;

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

	/** 재시도 없이 실패로 끝났을 때 (요청 상태 갱신 등). */
	default void onFailed(Job job, String reason) {
	}
}
