package app.adcheck.account.application.port;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.account.domain.Plan;
import app.adcheck.shared.domain.UserId;

/** 요금제·달마다 쓴 크레딧 저장소. 쓰기와 돌려주기는 DB 한 문장으로 해서 동시에 요청해도 한도를 넘지 않는다. */
public interface CreditStore {

	/** 운영자가 정한 요금제. 없으면 빈 값 */
	Optional<Plan> plan(UserId user);

	/** 그 달 쓴 수와 더 받은 수. 줄이 없으면 둘 다 0 */
	Usage usage(UserId user, LocalDate month);

	/** 쓴 수가 (allowance + 더 받은 수)보다 적을 때만 1 늘린다. @return 늘렸으면 true */
	boolean take(UserId user, LocalDate month, int allowance);

	/** 쓴 크레딧을 작업 번호와 잇는다 (실패하면 돌려주려고) */
	void link(UserId user, UUID jobId, LocalDate month);

	/** 이 작업에 쓴 크레딧을 한 번만 돌려준다. @return 돌려줬으면 true */
	boolean refund(UserId user, UUID jobId);

	record Usage(int used, int extra) {
	}
}
