package app.adcheck.notification.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.adcheck.notification.application.DeviceRegistry;
import app.adcheck.notification.application.PushNotifications;
import app.adcheck.notification.application.port.DeviceStore;
import app.adcheck.notification.application.port.PushSender;

/** 기기 저장소와 알림 전송 포트를 유스케이스에 연결한다. */
@Configuration
public class NotificationConfig {

	@Bean
	PushNotifications pushNotifications(DeviceStore devices, PushSender sender) {
		return new PushNotifications(devices, sender);
	}

	@Bean
	DeviceRegistry deviceRegistry(DeviceStore devices) {
		return new DeviceRegistry(devices);
	}
}
