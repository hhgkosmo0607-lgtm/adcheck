package app.adcheck.account.application.port;

import java.util.Map;
import app.adcheck.account.domain.Kind;
import app.adcheck.account.domain.Latest;
import app.adcheck.shared.domain.UserId;

/** 동의 이력을 남기고 종류별 최근 동의를 읽는다. */
public interface ConsentStore {
	void record(UserId user, Kind kind, String version, boolean agreed);
	Map<Kind, Latest> latest(UserId user);
}
