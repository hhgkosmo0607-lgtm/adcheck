package app.briefly.shared.domain;

/** 작업 실패의 재시도 여부와 최종 실패 때 사용자에게 보여 줄 문구. */
public interface RetryableFailure {

	boolean temporary();

	String failureMessage();
}
