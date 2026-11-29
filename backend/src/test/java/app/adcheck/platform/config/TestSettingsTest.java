package app.adcheck.platform.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

import app.adcheck.platform.storage.FileStorage;
import app.adcheck.platform.storage.LocalFileStorage;
import app.adcheck.support.IntegrationTest;

/**
 * 테스트는 이 컴퓨터의 실제 설정(backend/.env·local.properties)을 쓰지 않는다.
 * application.yml이 두 파일을 읽어 오므로, 테스트 설정(application-test.yml)에서 덮지 않으면 테스트 사진이
 * 실제 Supabase 저장소에 올라가고 실제 로그인·AI 키가 쓰인다 (10/8~10/13 실제로 그랬다, 작업 기록 §47).
 */
@IntegrationTest
class TestSettingsTest {

	@Autowired
	AdcheckProperties props;

	@Autowired
	FileStorage storage;

	@Autowired
	Environment env;

	@Test
	void testsDoNotReachRealServices() {
		assertThat(storage).isInstanceOf(LocalFileStorage.class);
        assertThat(env.getProperty("adcheck.openrouter.base-url")).isEqualTo("http://127.0.0.1:1");
        assertThat(env.getProperty("adcheck.openrouter.auth-url")).isEqualTo("http://127.0.0.1:1/auth");
		assertThat(env.getProperty("adcheck.anthropic.base-url")).isEqualTo("http://127.0.0.1:1");
		assertThat(env.getProperty("adcheck.openai.base-url")).isEqualTo("http://127.0.0.1:1");
		assertThat(props.storage().supabaseUrl()).isBlank();
		assertThat(props.storage().serviceRoleKey()).isBlank();
		assertThat(props.auth().supabaseUrl()).isBlank();
		for (String key : List.of("adcheck.fal.api-key", "adcheck.openrouter.api-key", "adcheck.gemini.api-key",
				"adcheck.anthropic.api-key", "adcheck.openai.api-key", "adcheck.gpu.api-key", "adcheck.gpu.base-url",
				"adcheck.instagram.app-secret", "adcheck.push.firebase-service-account")) {
			assertThat(env.getProperty(key, "")).as(key).isBlank();
		}
	}
}
