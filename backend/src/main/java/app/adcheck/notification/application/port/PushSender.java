package app.adcheck.notification.application.port;

import java.util.Map;

/** 폰 알림 한 건 보내기 (실제 구현은 FcmSender). */
public interface PushSender {

	/** @param data 앱이 열 화면을 정하는 값 (type, requestId) */
	record Push(String title, String body, Map<String, String> data) {
	}

	enum Result {
		SENT,
		/** 앱을 지웠거나 토큰이 바뀌어 더는 못 받는 기기 (지운다) */
		INVALID_TOKEN,
		FAILED,
		/** 알림 설정이 없어 보내지 않음 */
		OFF
	}

	boolean enabled();

	Result send(String deviceToken, Push push);
}
