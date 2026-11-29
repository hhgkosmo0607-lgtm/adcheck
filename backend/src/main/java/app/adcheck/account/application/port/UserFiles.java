package app.adcheck.account.application.port;

import java.util.UUID;

/** 사용자 ID에 속한 파일 전체를 지운다. */
public interface UserFiles {
	void deleteAll(UUID userId);
}
