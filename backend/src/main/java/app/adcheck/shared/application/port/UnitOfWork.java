package app.adcheck.shared.application.port;

import java.util.function.Supplier;

import app.adcheck.shared.domain.UserId;

/** 같은 사용자·범위의 저장을 차례로 실행하고, 실패하면 함께 되돌린다. */
public interface UnitOfWork {
	<T> T locked(UserId user, String scope, Supplier<T> action);
}
