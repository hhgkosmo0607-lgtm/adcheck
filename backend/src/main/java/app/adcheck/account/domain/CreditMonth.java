package app.adcheck.account.domain;

import java.time.YearMonth;

/**
 * 한 사용자의 한 달 크레딧.
 *
 * @param allowance 요금제가 주는 수 (설정)
 * @param extra     운영자가 이번 달에 더 준 수
 * @param used      이번 달 쓴 수 (실패해 돌려받은 것은 뺀 값)
 */
public record CreditMonth(Plan plan, YearMonth month, int allowance, int extra, int used) {

	public int total() {
		return allowance + extra;
	}

	public int remaining() {
		return Math.max(0, total() - used);
	}

	public boolean empty() {
		return remaining() == 0;
	}

	/** 남은 크레딧이 없을 때 보여 줄 말 */
	public String emptyMessage() {
		return "이번 달 만들 수 있는 횟수(" + total() + "번)를 모두 썼어요. 다음 달 1일에 다시 채워져요";
	}
}
