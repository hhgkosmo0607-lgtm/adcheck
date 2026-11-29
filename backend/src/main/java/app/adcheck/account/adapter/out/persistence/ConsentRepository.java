package app.adcheck.account.adapter.out.persistence;

import java.util.EnumMap;
import java.util.Map;

import org.springframework.stereotype.Repository;

import app.adcheck.account.application.port.ConsentStore;
import app.adcheck.account.domain.Kind;
import app.adcheck.account.domain.Latest;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.UserId;

@Repository
public class ConsentRepository implements ConsentStore {

	private final UserScopedJdbc db;

	public ConsentRepository(UserScopedJdbc db) {
		this.db = db;
	}

	public void record(UserId user, Kind kind, String version, boolean agreed) {
		db.sql(user, """
				insert into user_consents (user_id, kind, version, agreed) values (:userId, :kind, :version, :agreed)
				""").param("kind", kind.name()).param("version", version).param("agreed", agreed).update();
	}

	/** 종류별 가장 최근 기록 */
	public Map<Kind, Latest> latest(UserId user) {
		var out = new EnumMap<Kind, Latest>(Kind.class);
		db.sql(user, """
				select distinct on (kind) kind, version, agreed from user_consents
				where user_id = :userId order by kind, created_at desc
				""").query((rs, i) -> {
			out.put(Kind.valueOf(rs.getString("kind")), new Latest(rs.getString("version"), rs.getBoolean("agreed")));
			return null;
		}).list();
		return out;
	}
}
