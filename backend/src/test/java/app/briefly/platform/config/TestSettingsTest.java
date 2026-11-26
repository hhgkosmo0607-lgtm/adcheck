package app.briefly.platform.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

import app.briefly.platform.storage.FileStorage;
import app.briefly.platform.storage.LocalFileStorage;
import app.briefly.support.IntegrationTest;

/**
 * 테스트는 이 컴퓨터의 실제 설정(backend/.env·local.properties)을 쓰지 않는다.
 * application.yml이 두 파일을 읽어 오므로, 테스트 설정(application-test.yml)에서 덮지 않으면 테스트 사진이
 * 실제 Supabase 저장소에 올라가고 실제 로그인·AI 키가 쓰인다 (10/8~10/13 실제로 그랬다, 작업 기록 §47).
 */
@IntegrationTest
class TestSettingsTest {

	@Autowired
	BrieflyProperties props;

	@Autowired
	FileStorage storage;

	@Autowired
	Environment env;

	@Test
	void testsDoNotReachRealServices() {
		assertThat(storage).isInstanceOf(LocalFileStorage.class);
        assertThat(env.getProperty("briefly.openrouter.base-url")).isEqualTo("http://127.0.0.1:1");
        assertThat(env.getProperty("briefly.openrouter.auth-url")).isEqualTo("http://127.0.0.1:1/auth");
		assertThat(env.getProperty("briefly.anthropic.base-url")).isEqualTo("http://127.0.0.1:1");
		assertThat(env.getProperty("briefly.openai.base-url")).isEqualTo("http://127.0.0.1:1");
		assertThat(props.storage().supabaseUrl()).isBlank();
		assertThat(props.storage().serviceRoleKey()).isBlank();
		assertThat(props.auth().supabaseUrl()).isBlank();
		for (String key : List.of("briefly.fal.api-key", "briefly.openrouter.api-key", "briefly.gemini.api-key",
				"briefly.anthropic.api-key", "briefly.openai.api-key", "briefly.gpu.api-key", "briefly.gpu.base-url",
				"briefly.instagram.app-secret", "briefly.push.firebase-service-account")) {
			assertThat(env.getProperty(key, "")).as(key).isBlank();
		}
	}
}
