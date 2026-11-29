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
		if ("supabase".equals(s.type())) {
			return new SupabaseFileStorage(builder.clone(), s.supabaseUrl(), s.serviceRoleKey(), s.bucket());
		}
		return new LocalFileStorage(s.localDir());
	}
}
