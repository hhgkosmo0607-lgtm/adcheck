package app.adcheck.shared.application.port;

import java.util.UUID;
import java.util.function.Supplier;

import app.adcheck.shared.domain.UserId;

/**
 * 결과물(블로그 글·상세페이지·인스타 광고) 제작 크레딧. 요청할 때 1개 쓰고, 그 작업이 실패하면 돌려준다.
 * 구현은 account 모듈에 있다. 업무 모듈은 이 포트만 안다.
 */
public interface OutputCredits {

	/**
	 * 이번 달 크레딧 1개를 쓰고 작업을 등록한다. 남은 크레딧이 없으면 등록하지 않고 ConflictException을 던진다.
	 * 호출하는 쪽의 트랜잭션(UnitOfWork) 안에서 부른다. 등록이 실패하면 쓴 크레딧도 함께 되돌려진다.
	 *
	 * @param enqueue 작업을 등록하고 작업 번호를 돌려준다
	 * @return 작업 번호
	 */
	UUID spend(UserId user, Supplier<UUID> enqueue);

	/**
	 * AI를 부르기 전에 크레딧 1개를 DB 한 문장으로 잡아 둔다. 남은 크레딧이 없으면 spend와 같은 말로 ConflictException.
	 * 마지막 크레딧에 두 요청이 동시에 오면 하나만 잡고, 다른 하나는 AI를 부르기 전에 거절된다.
	 * 잡은 크레딧은 spend(user, hold, enqueue)로 작업에 쓰거나, refund(user, hold)로 놓는다 (이미 썼으면 놓기는 아무것도 하지 않는다).
	 * 쓰는 동안(AI를 부르는 동안) keep으로 기한을 늘린다. 서버가 꺼져 놓지 못한 것은 기한(30분)이 지나면 작업 대기열의 회수 주기가 돌려준다.
	 *
	 * @return 잡아 둔 번호
	 */
	UUID hold(UserId user);

	/**
	 * 잡아 둔 크레딧(hold)으로 작업을 등록한다. hold가 null이거나 기한이 지났거나 이미 돌려줬으면 spend(user, enqueue)처럼 새로 쓴다.
	 * 호출하는 쪽의 트랜잭션 안에서 부른다.
	 */
	UUID spend(UserId user, UUID hold, Supplier<UUID> enqueue);

	/** 잡아 둔 크레딧의 기한을 지금부터 30분으로 늘린다 (쓰는 동안 주기적으로 부른다). 이미 썼거나 돌려줬으면 아무것도 하지 않는다 */
	void keep(UserId user, UUID hold);

	/** 잡아 둔 크레딧을 기한이 지났을 때만 돌려준다. 돌려주는 문장 안에서 기한을 다시 본다. @return 돌려줬으면 true */
	boolean expire(UserId user, UUID hold);

	/**
	 * 남은 크레딧이 없으면 spend와 같은 말로 ConflictException을 던진다. 아무것도 바꾸지 않는다.
	 * AI를 부르거나 저장하기 전에 안내용으로 먼저 본다. 동시에 온 요청은 spend가 막는다.
	 */
	void requireLeft(UserId user);

	/** 이 작업에 쓴 크레딧을 돌려준다. 크레딧을 쓰지 않은 작업이거나 이미 돌려줬으면 아무것도 하지 않는다. */
	void refund(UserId user, UUID jobId);
}
