package app.adcheck.platform.storage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import app.adcheck.platform.config.AdcheckProperties;

@Configuration
public class StorageConfig {

	@Bean
	FileStorage fileStorage(AdcheckProperties props, RestClient.Builder builder) {
		var s = props.storage();
		// 모르는 값(앞뒤 공백 포함)이면 조용히 로컬 디스크로 떨어지지 않고 멈춘다. 값은 출력하지 않는다
		return switch (s.type()) {
			case "supabase" -> new SupabaseFileStorage(builder.clone(), s.supabaseUrl(), s.serviceRoleKey(), s.bucket());
			case "local" -> new LocalFileStorage(s.localDir());
			default -> throw new IllegalStateException("STORAGE_TYPE은 local 또는 supabase여야 합니다 (앞뒤 공백 없이)");
		};
	}
}
