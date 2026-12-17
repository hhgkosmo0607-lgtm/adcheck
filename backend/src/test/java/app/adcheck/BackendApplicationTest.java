package app.adcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;

import app.adcheck.platform.config.ProductionSettingsCheck;

class BackendApplicationTest {

	@Test
	void mainChecksProductionSettingsBeforeStarting() {
		assertThat(BackendApplication.application().getListeners()).hasAtLeastOneElementOfType(ProductionSettingsCheck.class);
	}

	@Test
	void productionWithoutSettingsStopsBeforeTouchingTheDatabase() {
		var app = BackendApplication.application();
		app.setWebApplicationType(WebApplicationType.NONE);
		// 이 컴퓨터의 backend/.env·local.properties를 읽지 않게 설정 가져오기를 끈다
		assertThatThrownBy(() -> app.run("--adcheck.env=production", "--spring.config.import=", "--spring.datasource.url="))
				.hasMessageContaining("운영 설정에 문제가 있어").hasMessageContaining("DATABASE_URL");
	}

	@Test
	void unresolvablePlaceholderInPasswordNeverReachesTheMessage() {
		var app = BackendApplication.application();
		app.setWebApplicationType(WebApplicationType.NONE);
		assertThatThrownBy(() -> app.run("--adcheck.env=production", "--spring.config.import=",
				"--spring.datasource.password=pw-secret-${NOT_THERE}-tail"))
				.hasNoCause()
				.hasMessageContaining("DATABASE_PASSWORD")
				.message().doesNotContain("pw-secret", "NOT_THERE");
	}
}
