package app.adcheck.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import app.adcheck.platform.config.AdcheckProperties;

/** 저장소 종류를 모르는 값으로 적으면 조용히 로컬 디스크로 떨어지지 않고 멈춘다. 빈 버킷 이름은 기본 버킷이다. */
class StorageConfigTest {

	static AdcheckProperties with(AdcheckProperties.Storage storage) {
		return new AdcheckProperties(null, null, null, null, null, storage, null, null, null);
	}

	static AdcheckProperties.Storage storage(String type, String bucket) {
		return new AdcheckProperties.Storage(type, Path.of("build/test-storage"), "https://abcd.supabase.co", "service-key", bucket);
	}

	@Test
	void knownTypesPickTheirStorage() {
		var config = new StorageConfig();
		assertThat(config.fileStorage(with(storage("local", "adcheck")), RestClient.builder())).isInstanceOf(LocalFileStorage.class);
		assertThat(config.fileStorage(with(storage("supabase", "adcheck")), RestClient.builder())).isInstanceOf(SupabaseFileStorage.class);
		// .env.example을 그대로 복사한 빈 줄(STORAGE_TYPE=)은 기본값 local
		assertThat(config.fileStorage(with(storage("", "adcheck")), RestClient.builder())).isInstanceOf(LocalFileStorage.class);
	}

	@Test
	void unknownTypeStopsInsteadOfFallingBackToLocalDisk() {
		var config = new StorageConfig();
		for (String type : new String[] { "supabase ", " local", "Supabase", "s3" }) {
			assertThatThrownBy(() -> config.fileStorage(with(storage(type, "adcheck")), RestClient.builder()))
					.as("[" + type + "]").isInstanceOf(IllegalStateException.class).hasMessageContaining("STORAGE_TYPE");
		}
	}

	@Test
	void emptyBucketNameMeansTheDefaultBucket() {
		assertThat(storage("supabase", "").bucket()).isEqualTo("adcheck");
		assertThat(storage("supabase", "  ").bucket()).isEqualTo("adcheck");
		assertThat(storage("supabase", null).bucket()).isEqualTo("adcheck");
		assertThat(storage("supabase", "photos").bucket()).isEqualTo("photos");
	}
}
