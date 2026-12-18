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

	/**
	 * take와 같지만, 늘리면서 잡아 둔 번호(hold)로 credit_spends 줄을 기한과 함께 같은 문장에서 남긴다.
	 * 서버가 사이에 꺼져도 "쓴 수만 늘고 줄은 없는" 일이 없다. @return 잡았으면 true
	 */
	boolean hold(UserId user, LocalDate month, int allowance, UUID hold);

	/** 잡아 둔 크레딧을 작업 번호로 바꾼다. 아직 잡혀 있고 기한 안일 때만. @return 바꿨으면 true */
	boolean useHold(UserId user, UUID hold, UUID jobId);

	/** 잡아 둔 크레딧의 기한을 늘린다 (쓰는 동안). 아직 잡혀 있을 때만. @return 늘렸으면 true */
	boolean keepHold(UserId user, UUID hold);

	/** 잡아 둔 크레딧을 기한이 지났을 때만 돌려준다 (돌려주는 문장 안에서 기한을 다시 본다). @return 돌려줬으면 true */
	boolean expireHold(UserId user, UUID hold);

	/** 쓴 크레딧을 작업 번호와 잇는다 (실패하면 돌려주려고) */
	void link(UserId user, UUID jobId, LocalDate month);

	/** 이 작업에 쓴 크레딧을 한 번만 돌려준다. @return 돌려줬으면 true */
	boolean refund(UserId user, UUID jobId);

	record Usage(int used, int extra) {
	}
}
