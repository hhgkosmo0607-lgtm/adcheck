package app.briefly.account.application.port;

import java.util.Map;
import app.briefly.account.domain.Kind;
import app.briefly.account.domain.Latest;
import app.briefly.shared.domain.UserId;

/** 동의 이력을 남기고 종류별 최근 동의를 읽는다. */
public interface ConsentStore {
	void record(UserId user, Kind kind, String version, boolean agreed);
	Map<Kind, Latest> latest(UserId user);
}
