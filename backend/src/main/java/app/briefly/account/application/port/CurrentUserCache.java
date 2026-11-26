package app.briefly.account.application.port;

import java.util.UUID;

/** 삭제한 사용자를 로그인 캐시에서 잊는다. */
public interface CurrentUserCache {
	void forget(UUID userId);
}
