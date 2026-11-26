package app.briefly.platform.storage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import app.briefly.platform.config.BrieflyProperties;

@Configuration
public class StorageConfig {

	@Bean
	FileStorage fileStorage(BrieflyProperties props, RestClient.Builder builder) {
		var s = props.storage();
		if ("supabase".equals(s.type())) {
			return new SupabaseFileStorage(builder.clone(), s.supabaseUrl(), s.serviceRoleKey(), s.bucket());
		}
		return new LocalFileStorage(s.localDir());
	}
}
