package app.adcheck.account.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.account.application.port.CurrentUserCache;
import app.adcheck.account.application.port.LoginAccounts;
import app.adcheck.account.application.port.UserDataEraser;
import app.adcheck.account.application.port.UserFiles;
import app.adcheck.shared.domain.UserId;

/**
 * 계정 삭제 (앱 심사 필수, 웹 회원탈퇴도 같이 쓴다). 되돌릴 수 없다.
 *
 * 순서: DB → 현재 사용자 캐시 → 파일 → 로그인 계정.
 * 1. DB: 사용자 한 줄을 지우면 브랜드·제품·사진 기록·광고·결과물·게시 기록·인스타 연결·동의 기록이 모두 함께 지워진다
 *    (모든 사용자 데이터 표가 users를 on delete cascade로 가리킨다). 기다리던 제작 작업도 같이 사라진다.
 *    AI 지출은 지우기 전에 제공자·달별 합으로만 남긴다 (지출 한도가 줄지 않게, 사용자 번호 없이)
 * 2. 파일: 사진·카드 이미지 ({userId}/ 아래 전부)
 * 3. Supabase 로그인 계정
 * 인스타에 이미 올라간 게시물은 남는다. 중간에 실패해도 다시 부르면 남은 것을 마저 지운다 (지운 것은 건너뛴다).
 */
public class DeleteAccount {

	private static final Logger log = LoggerFactory.getLogger(DeleteAccount.class);

	private final UserDataEraser db;
	private final UserFiles storage;
	private final LoginAccounts accounts;
	private final CurrentUserCache users;

	public DeleteAccount(UserDataEraser db, UserFiles storage, LoginAccounts accounts, CurrentUserCache users) {
		this.db = db;
		this.storage = storage;
		this.accounts = accounts;
		this.users = users;
	}

	public void delete(UserId user) {
		int rows = db.erase(user);
		// 같은 로그인 토큰으로 다시 들어오면 빈 사용자로 새로 만든다 (지운 사용자를 있다고 기억하지 않게)
		users.forget(user.value());
		storage.deleteAll(user.value());
		boolean login = accounts.delete(user.value());
		log.info("계정 삭제: {} (DB {}, 로그인 계정 {})", user.value(), rows > 0 ? "지움" : "이미 없음",
				login ? "지움" : "건너뜀(Supabase 설정 없음)");
	}
}
