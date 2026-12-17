package app.adcheck.platform.config;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;

/**
 * 설정을 다 읽은 뒤, DB에 붙거나 빈을 만들기 전에 운영 설정을 검사한다 (BackendApplication.main에서 붙인다).
 * 문제가 있으면 예외로 시작을 멈춘다. 메시지에는 환경 변수 이름만 있다.
 */
public class ProductionSettingsCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

	@Override
	public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
		ProductionSettings.check(event.getEnvironment());
	}
}
