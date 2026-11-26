package app.briefly.notification.application;

import app.briefly.notification.application.port.DeviceStore;
import app.briefly.notification.domain.DevicePlatform;
import app.briefly.shared.domain.UserId;

/** 폰 알림 기기 등록·해제. */
public class DeviceRegistry {

	private final DeviceStore devices;

	public DeviceRegistry(DeviceStore devices) {
		this.devices = devices;
	}

	public void register(UserId user, DevicePlatform platform, String token) {
		devices.register(user, platform, token);
	}

	public void unregister(UserId user, String token) {
		devices.unregister(user, token);
	}
}
