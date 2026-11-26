package app.briefly.platform.job;

import java.time.Duration;

/**
 * 지금은 할 수 없지만 시간이 지나면 되는 작업 (인스타 하루 게시 한도 등).
 * 시도 횟수를 쓰지 않고 delay 뒤에 다시 대기열에 넣는다. 몇 번 미룰지는 처리기가 정한다.
 */
public class DeferJob extends RuntimeException {

	private final Duration delay;

	public DeferJob(String message, Duration delay) {
		super(message);
		this.delay = delay;
	}

	public Duration delay() {
		return delay;
	}
}
