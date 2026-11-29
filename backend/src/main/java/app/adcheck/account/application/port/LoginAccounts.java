package app.adcheck.account.application.port;

import java.util.UUID;

/** 로그인 계정 삭제. 이미 없으면 true, 설정이 없어 건너뛰면 false. */
public interface LoginAccounts {
	boolean delete(UUID userId);
}
