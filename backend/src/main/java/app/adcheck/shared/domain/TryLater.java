package app.adcheck.shared.domain;

import java.time.Duration;

/**
 * 지금은 할 수 없고 시간이 지나면 되는 일 (예: 다른 서버가 사진을 분석 중). 작업 안에서 던지면
 * 작업 처리기가 실패로 세지 않고 delay 뒤 다시 돌린다.
 */
public class TryLater extends RuntimeException {

	private final Duration delay;

	public TryLater(String message, Duration delay) {
		super(message);
		this.delay = delay;
	}

	public Duration delay() {
		return delay;
	}
}
