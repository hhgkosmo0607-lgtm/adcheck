package app.briefly.notification.adapter.in.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import app.briefly.shared.domain.UserId;
import app.briefly.notification.application.DeviceRegistry;
import app.briefly.notification.domain.DevicePlatform;

/** 폰 알림을 받을 기기 등록·해제 (앱이 부른다). */
@RestController
public class DeviceController {

	private final DeviceRegistry devices;

	public DeviceController(DeviceRegistry devices) {
		this.devices = devices;
	}

	/** @param token FCM 등록 토큰 */
	public record RegisterDevice(@NotNull DevicePlatform platform, @NotBlank @Size(max = 4096) String token) {
	}

	public record UnregisterDevice(@NotBlank @Size(max = 4096) String token) {
	}

	/** 기기 등록·갱신. 앱이 켜질 때마다 불러도 된다. 같은 기기가 다른 계정으로 로그인하면 그 계정으로 옮긴다 */
	@PostMapping("/api/devices")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void registerDevice(UserId user, @Valid @RequestBody RegisterDevice body) {
		devices.register(user, body.platform(), body.token().strip());
	}

	/** 기기 해제 (로그아웃 때). 없는 토큰이어도 204 */
	@PostMapping("/api/devices/unregister")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void unregisterDevice(UserId user, @Valid @RequestBody UnregisterDevice body) {
		devices.unregister(user, body.token().strip());
	}
}
