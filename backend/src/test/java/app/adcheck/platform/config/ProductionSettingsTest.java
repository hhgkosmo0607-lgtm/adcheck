package app.adcheck.platform.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.cors.CorsConfiguration;

/**
 * 운영(ADCHECK_ENV=production)으로 띄울 때 꼭 필요한 설정이 빠졌거나 개발용이면 시작을 멈춘다.
 * 알릴 때는 환경 변수 이름만 쓰고 값은 절대 쓰지 않는다.
 */
class ProductionSettingsTest {

	static final String ENC_KEY = "c2VjcmV0LWtleS1zZWNyZXQta2V5LXNlY3JldC1rZXk="; // 32바이트
	static final String SIGNING_KEY = "url-signing-key-that-is-long-enough-0001";
	static final String DB_PASSWORD = "db-password-should-never-be-printed";

	/** 운영에 필요한 값이 다 들어 있는 설정 (가짜 값) */
	static MockEnvironment production() {
		var env = new MockEnvironment();
		Map.ofEntries(
				Map.entry("adcheck.env", "production"),
				Map.entry("spring.datasource.url", "jdbc:postgresql://db.example.com:5432/postgres?sslmode=require"),
				Map.entry("spring.datasource.username", "adcheck"),
				Map.entry("spring.datasource.password", DB_PASSWORD),
				Map.entry("adcheck.auth.supabase-url", "https://abcd.supabase.co"),
				Map.entry("adcheck.crypto.keys.1", ENC_KEY),
				Map.entry("adcheck.crypto.url-signing-key", SIGNING_KEY),
				Map.entry("adcheck.web-origin", "https://app.example.com"),
				Map.entry("adcheck.public-base-url", "https://api.example.com"),
				Map.entry("adcheck.storage.type", "supabase"),
				Map.entry("adcheck.storage.supabase-url", "https://abcd.supabase.co"),
				Map.entry("adcheck.storage.service-role-key", "service-role-key-value"),
				Map.entry("adcheck.llm.provider", "routed"),
				Map.entry("adcheck.anthropic.api-key", "anthropic-key-value"),
				Map.entry("adcheck.anthropic.model", "claude-opus-5-5"))
				.forEach(env::setProperty);
		return env;
	}

	@Test
	void completeProductionSettingsPass() {
		assertThat(ProductionSettings.problems(production())).isEmpty();
		ProductionSettings.check(production());
	}

	@Test
	void developmentIsNotChecked() {
		var empty = new MockEnvironment();
		assertThat(ProductionSettings.problems(empty)).isEmpty();
		empty.setProperty("adcheck.env", "development");
		assertThat(ProductionSettings.problems(empty)).isEmpty();
		ProductionSettings.check(empty);
	}

	@Test
	void unknownEnvironmentNameStops() {
		// "prod"처럼 잘못 적으면 조용히 개발로 돌지 않게 한다
		var env = new MockEnvironment().withProperty("adcheck.env", "prod");
		assertThat(ProductionSettings.problems(env)).singleElement().asString().startsWith("ADCHECK_ENV");
	}

	@Test
	void missingSettingsAreListedTogetherByName() {
		var env = new MockEnvironment().withProperty("adcheck.env", "production");
		assertThat(names(env)).contains("DATABASE_URL", "DATABASE_USER", "DATABASE_PASSWORD", "SUPABASE_URL",
				"ADCHECK_ENC_KEY_V1", "ADCHECK_URL_SIGNING_KEY", "WEB_ORIGIN", "PUBLIC_BASE_URL", "STORAGE_TYPE");
	}

	@Test
	void addressesMustBeHttpsAndNotLocal() {
		var env = production();
		env.setProperty("adcheck.web-origin", "http://app.example.com");
		env.setProperty("adcheck.public-base-url", "https://localhost:8080");
		env.setProperty("adcheck.auth.supabase-url", "http://127.0.0.1:54321");
		assertThat(names(env)).containsExactlyInAnyOrder("WEB_ORIGIN", "PUBLIC_BASE_URL", "SUPABASE_URL");
	}

	@Test
	void localStorageStops() {
		var env = production();
		env.setProperty("adcheck.storage.type", "local");
		assertThat(names(env)).containsExactly("STORAGE_TYPE");
		env.setProperty("adcheck.storage.type", "supabase");
		env.setProperty("adcheck.storage.service-role-key", "");
		assertThat(names(env)).containsExactly("SUPABASE_SERVICE_ROLE_KEY");
	}

	@Test
	void developmentKeysStop() {
		var env = production();
		env.setProperty("adcheck.crypto.keys.1", "ZGV2LWtleS1kZXYta2V5LWRldi1rZXktZGV2LWtleTE="); // 개발 서버 키
		env.setProperty("adcheck.crypto.url-signing-key", "dev-url-signing-key");
		env.setProperty("adcheck.auth.jwt-secret", "test-secret-test-secret-test-secret-0123456789");
		assertThat(names(env)).containsExactlyInAnyOrder("ADCHECK_ENC_KEY_V1", "ADCHECK_URL_SIGNING_KEY", "SUPABASE_JWT_SECRET");
	}

	/** 패딩(=)만 뺀 개발 키도 TokenCipher에서는 같은 32바이트로 풀리므로 막는다 */
	@ParameterizedTest
	@ValueSource(strings = { "ZGV2LWtleS1kZXYta2V5LWRldi1rZXktZGV2LWtleTE", "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE",
			"YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXphYmNkZWY" })
	void developmentEncryptionKeyWithoutPaddingStops(String key) {
		var env = production();
		env.setProperty("adcheck.crypto.keys.1", key);
		assertThat(ProductionSettings.problems(env)).singleElement().asString()
				.isEqualTo("ADCHECK_ENC_KEY_V1: 개발용 값입니다");
	}

	@Test
	void encryptionKeyMustBe32BytesOfBase64() {
		var env = production();
		env.setProperty("adcheck.crypto.keys.1", "not base64 !!");
		assertThat(names(env)).containsExactly("ADCHECK_ENC_KEY_V1");
		env.setProperty("adcheck.crypto.keys.1", "c2hvcnQ="); // 5바이트
		assertThat(names(env)).containsExactly("ADCHECK_ENC_KEY_V1");
	}

	@Test
	void developmentAiPathsStop() {
		var env = production();
		env.setProperty("adcheck.llm.cli-model", "claude/opus");
		env.setProperty("adcheck.llm.mailbox-dir", "data/mailbox");
		assertThat(names(env)).containsExactlyInAnyOrder("ADCHECK_LLM_CLI_MODEL", "ADCHECK_LLM_MAILBOX_DIR");
	}

	@Test
	void developmentProfileStops() {
		var env = production();
		env.setActiveProfiles("dev");
		assertThat(names(env)).containsExactly("SPRING_PROFILES_ACTIVE");
	}

	@Test
	void noUsableAiKeyStops() {
		var env = production();
		env.setProperty("adcheck.anthropic.api-key", "");
		assertThat(names(env)).containsExactly("LLM_PROVIDER");

		// OpenAI는 키와 모델이 둘 다 있어야 부를 수 있다
		env.setProperty("adcheck.openai.api-key", "openai-key-value");
		assertThat(names(env)).containsExactly("LLM_PROVIDER");
		env.setProperty("adcheck.openai.model", "some-model");
		assertThat(names(env)).isEmpty();
	}

	@Test
	void autoProviderNeedsOneOfItsKeys() {
		var env = production();
		env.setProperty("adcheck.llm.provider", "auto");
		assertThat(names(env)).containsExactly("LLM_PROVIDER");
		env.setProperty("adcheck.gemini.api-key", "gemini-key-value");
		assertThat(names(env)).isEmpty();

		env.setProperty("adcheck.llm.provider", "fal");
		assertThat(names(env)).containsExactly("FAL_KEY");
		env.setProperty("adcheck.llm.provider", "something");
		assertThat(names(env)).containsExactly("LLM_PROVIDER");
	}

	@Test
	void extraAddressesMustAlsoBePublicHttps() {
		var env = production();
		env.setProperty("adcheck.cors-extra-origins", "https://ok.example.com, http://192.168.0.29:3000");
		env.setProperty("adcheck.browser-base-url", "http://localhost:8080");
		assertThat(names(env)).containsExactlyInAnyOrder("ADCHECK_CORS_EXTRA_ORIGINS", "ADCHECK_BROWSER_BASE_URL");
	}

	@Test
	void instagramNeedsSecretAndPublicCallbackWhenTurnedOn() {
		var env = production();
		env.setProperty("adcheck.instagram.app-id", "123");
		env.setProperty("adcheck.instagram.redirect-uri", "http://localhost:8080/api/public/instagram/callback");
		assertThat(names(env)).containsExactlyInAnyOrder("INSTAGRAM_APP_SECRET", "INSTAGRAM_REDIRECT_URI");
	}

	@Test
	void stopMessageNamesVariablesButNeverValues() {
		var env = production();
		env.setProperty("adcheck.web-origin", "http://secret-origin.example.com");
		env.setProperty("adcheck.storage.type", "local");
		env.setProperty("spring.datasource.url", "");

		assertThatThrownBy(() -> ProductionSettings.check(env))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("WEB_ORIGIN").hasMessageContaining("STORAGE_TYPE").hasMessageContaining("DATABASE_URL")
				.message().doesNotContain("secret-origin", DB_PASSWORD, ENC_KEY, SIGNING_KEY, "anthropic-key-value");
	}

	@Test
	void whitespaceAroundValuesStopsBecauseTheRealSettingWouldNotMatch() {
		// 검사는 "supabase"로 보고 통과시키는데 실제 저장소 설정은 "supabase "를 받아 로컬로 떨어지던 문제
		var env = production();
		env.setProperty("adcheck.storage.type", "supabase ");
		env.setProperty("adcheck.web-origin", " https://app.example.com");
		assertThat(names(env)).containsExactlyInAnyOrder("STORAGE_TYPE", "WEB_ORIGIN");
		assertThat(ProductionSettings.problems(env)).allSatisfy(p -> assertThat(p).contains("공백"));
	}

	@Test
	void unresolvablePlaceholderNamesTheVariableButNeverTheValue() {
		var env = production();
		env.setProperty("spring.datasource.password", "pw-secret-${NOT_THERE}-tail");
		assertThat(names(env)).containsExactly("DATABASE_PASSWORD");
		assertThatThrownBy(() -> ProductionSettings.check(env))
				.hasNoCause()
				.hasMessageContaining("DATABASE_PASSWORD")
				.message().doesNotContain("pw-secret", "NOT_THERE", "-tail");
	}

	@Test
	void emptyModelAndBaseUrlUseTheSameDefaultsAsTheRealSettings() {
		// AnthropicProperties·OpenAiProperties는 빈 값이면 기본 모델·기본 주소를 쓴다. 검사도 같아야 한다
		var env = production();
		env.setProperty("adcheck.anthropic.model", "");
		assertThat(names(env)).isEmpty();

		env.setProperty("adcheck.anthropic.api-key", "");
		env.setProperty("adcheck.openai.api-key", "openai-key-value");
		env.setProperty("adcheck.openai.model", "some-model");
		env.setProperty("adcheck.openai.base-url", "");
		assertThat(names(env)).isEmpty();
	}

	/**
	 * WEB_ORIGIN은 브라우저가 보내는 Origin(https://도메인[:포트])과 같아야 CORS가 통과한다.
	 * 경로·쿼리·프래그먼트·사용자 정보가 붙으면 맞지 않는다. 끝의 /도 막는다 (InstagramController가 뒤에 "/instagram/connected"를 붙여 //가 된다)
	 */
	@ParameterizedTest
	@ValueSource(strings = { "https://app.example.com/login", "https://app.example.com/", "https://app.example.com?x=1",
			"https://app.example.com#top", "https://user@app.example.com" })
	void webOriginMustBeABareOrigin(String origin) {
		var env = production();
		env.setProperty("adcheck.web-origin", origin);
		assertThat(names(env)).as(origin).containsExactly("WEB_ORIGIN");
	}

	@ParameterizedTest
	@ValueSource(strings = { "https://b.example.com/path", "https://b.example.com?x=1", "https://b.example.com#top", "https://u@b.example.com" })
	void extraCorsOriginsMustBeBareOrigins(String origin) {
		var env = production();
		env.setProperty("adcheck.cors-extra-origins", "https://a.example.com," + origin);
		assertThat(names(env)).as(origin).containsExactly("ADCHECK_CORS_EXTRA_ORIGINS");
	}

	/** 추가 CORS 주소의 끝 / 하나는 Spring이 떼고 비교하므로 통과시킨다 (SecurityConfig는 이 목록을 그대로 넘긴다) */
	@Test
	void trailingSlashOnAnExtraOriginStillMatches() {
		var cors = new CorsConfiguration();
		cors.setAllowedOrigins(List.of("https://b.example.com/"));
		assertThat(cors.checkOrigin("https://b.example.com")).isNotNull();
		var env = production();
		env.setProperty("adcheck.cors-extra-origins", "https://b.example.com/");
		assertThat(names(env)).isEmpty();
	}

	/** 뒤에 경로를 붙여 쓰는 기본 주소: 쿼리·프래그먼트·사용자 정보가 있거나 끝이 /면 //·?가 섞인 주소가 된다 */
	@ParameterizedTest
	@ValueSource(strings = { "adcheck.public-base-url=https://api.example.com?x=1=PUBLIC_BASE_URL",
			"adcheck.public-base-url=https://api.example.com#top=PUBLIC_BASE_URL",
			"adcheck.public-base-url=https://u@api.example.com=PUBLIC_BASE_URL",
			"adcheck.public-base-url=https://api.example.com/=PUBLIC_BASE_URL",
			"adcheck.browser-base-url=https://img.example.com/?a=ADCHECK_BROWSER_BASE_URL",
			"adcheck.auth.supabase-url=https://abcdefgh.supabase.co/=SUPABASE_URL" })
	void baseUrlsHaveNoQueryFragmentUserOrTrailingSlash(String row) {
		int first = row.indexOf('='), last = row.lastIndexOf('=');
		var env = production();
		env.setProperty(row.substring(0, first), row.substring(first + 1, last));
		assertThat(names(env)).as(row).containsExactly(row.substring(last + 1));
	}

	@Test
	void baseUrlMayHaveAPath() {
		var env = production();
		env.setProperty("adcheck.public-base-url", "https://example.com/adcheck");
		assertThat(names(env)).isEmpty();
	}

	/** 제공자 주소는 호스트가 있는 절대 http(s) 주소여야 한다 (상대 경로면 검사는 지나도 호출이 실패한다) */
	@ParameterizedTest
	@ValueSource(strings = { "adcheck.anthropic.base-url=/v1=ANTHROPIC_BASE_URL", "adcheck.anthropic.base-url=api.anthropic.com=ANTHROPIC_BASE_URL",
			"adcheck.openai.base-url=/v1=OPENAI_BASE_URL", "adcheck.openai.base-url=ftp://api.example.com/v1=OPENAI_BASE_URL",
			"adcheck.openai.base-url=https:///v1=OPENAI_BASE_URL", "adcheck.gpu.base-url=10.0.0.5:8000/v1=GPU_LLM_BASE_URL",
			"adcheck.gpu.base-url=/v1=GPU_LLM_BASE_URL" })
	void providerAddressesMustBeAbsoluteHttpWithAHost(String row) {
		int first = row.indexOf('='), last = row.lastIndexOf('=');
		var env = production();
		env.setProperty("adcheck.gpu.model", "gpu-model");
		env.setProperty(row.substring(0, first), row.substring(first + 1, last));
		assertThat(names(env)).as(row).containsExactly(row.substring(last + 1));
	}

	/** 자체 GPU는 내부망 http 주소가 정당할 수 있어 막지 않는다 */
	@Test
	void gpuMayUseAnInternalHttpAddress() {
		var env = production();
		env.setProperty("adcheck.gpu.base-url", "http://10.0.0.5:8000/v1");
		env.setProperty("adcheck.gpu.model", "gpu-model");
		assertThat(names(env)).isEmpty();
		env.setProperty("adcheck.gpu.base-url", "http://gpu.internal:8000/v1");
		assertThat(names(env)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "https://172.16.0.1", "https://172.31.255.255:8443", "https://169.254.169.254",
			"https://localhost.", "https://LOCALHOST", "https://app.localhost.", "https://[::1]", "https://[fd12:3456::1]",
			"https://[fc00::1]", "https://[fe80::1]", "https://[::ffff:127.0.0.1]", "https://[::]", "https://0.0.0.0",
			"https://100.64.0.1", "https://10.1.2.3", "https://192.168.0.29", "https://127.1.2.3", "https://2130706433",
			"https://127.1", "http://app.example.com", "app.example.com", "https://" })
	void privateOrLocalAddressesAreRefused(String address) {
		var env = production();
		env.setProperty("adcheck.web-origin", address);
		assertThat(names(env)).as(address).containsExactly("WEB_ORIGIN");
	}

	@ParameterizedTest
	@ValueSource(strings = { "https://app.example.com", "https://172.15.0.1", "https://172.32.0.1", "https://[2001:db8::1]",
			"https://localhost-shop.example.com" })
	void publicAddressesPass(String address) {
		var env = production();
		env.setProperty("adcheck.web-origin", address);
		assertThat(names(env)).as(address).isEmpty();
	}

	/** 문제마다 맨 앞의 환경 변수 이름 */
	private static List<String> names(MockEnvironment env) {
		return ProductionSettings.problems(env).stream().map(p -> p.split(":", 2)[0]).toList();
	}
}
