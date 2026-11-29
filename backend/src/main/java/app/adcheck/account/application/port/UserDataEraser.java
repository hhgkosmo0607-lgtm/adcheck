package app.adcheck.account.application.port;

import app.adcheck.shared.domain.UserId;

/** 사용자 DB 행과 연쇄 데이터를 지우고 삭제 행 수를 돌려준다. */
public interface UserDataEraser {
	int erase(UserId user);
}
