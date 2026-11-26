package app.briefly.notification.application.port;

import java.util.List;

import app.briefly.notification.domain.DevicePlatform;
import app.briefly.shared.domain.UserId;

/** 사용자의 기기를 등록·해제하고 알림을 받을 토큰을 읽는다. */
public interface DeviceStore {

	void register(UserId user, DevicePlatform platform, String token);

	void unregister(UserId user, String token);

	List<String> tokens(UserId user);
}
