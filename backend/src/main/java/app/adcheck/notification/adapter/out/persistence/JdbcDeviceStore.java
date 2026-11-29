package app.adcheck.notification.adapter.out.persistence;

import java.util.List;

import org.springframework.stereotype.Repository;

import app.adcheck.notification.application.port.DeviceStore;
import app.adcheck.notification.domain.DevicePlatform;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.UserId;

/** 폰 알림을 받을 기기 (FCM 등록 토큰). */
@Repository
public class JdbcDeviceStore implements DeviceStore {

	private final UserScopedJdbc db;

	public JdbcDeviceStore(UserScopedJdbc db) {
		this.db = db;
	}

	/** 등록·갱신. 같은 기기가 다른 계정으로 로그인하면 이 계정으로 옮긴다 (로그아웃 때 해제를 못 했을 수 있어서) */
	@Override
	public void register(UserId user, DevicePlatform platform, String token) {
		db.sql(user, """
				insert into devices (token, user_id, platform) values (:token, :userId, :platform)
				on conflict (token) do update set user_id = :userId, platform = :platform, updated_at = now()
				""").param("token", token).param("platform", platform.name()).update();
	}

	@Override
	public void unregister(UserId user, String token) {
		db.sql(user, "delete from devices where token = :token and user_id = :userId").param("token", token).update();
	}

	@Override
	public List<String> tokens(UserId user) {
		return db.sql(user, "select token from devices where user_id = :userId order by updated_at desc")
				.query(String.class).list();
	}
}
