package app.adcheck.platform.job;

import java.time.Duration;

import app.adcheck.shared.domain.TryLater;

/**
 * 지금은 할 수 없지만 시간이 지나면 되는 작업 (인스타 하루 게시 한도 등).
 * 시도 횟수를 쓰지 않고 delay 뒤에 다시 대기열에 넣는다. 몇 번 미룰지는 처리기가 정한다.
 * 업무 모듈은 같은 뜻으로 TryLater를 던진다.
 */
public class DeferJob extends TryLater {

	public DeferJob(String message, Duration delay) {
		super(message, delay);
	}
}
