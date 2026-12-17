package app.adcheck;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import app.adcheck.platform.config.ProductionSettingsCheck;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class BackendApplication {

	public static void main(String[] args) {
		application().run(args);
	}

	static SpringApplication application() {
		var app = new SpringApplication(BackendApplication.class);
		// ADCHECK_ENV=production이면 꼭 필요한 설정을 먼저 검사한다 (docs/deploy.md). 비우면 개발이라 검사하지 않는다
		app.addListeners(new ProductionSettingsCheck());
		return app;
	}
}
