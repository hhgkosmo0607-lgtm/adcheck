package app.adcheck.platform.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 서버 환경 설정. 비밀값(키·토큰)은 전부 환경 변수로만 들어온다. */
@ConfigurationProperties("adcheck")
public record AdcheckProperties(
		@DefaultValue("http://localhost:3000") String webOrigin,
		@DefaultValue("http://localhost:8080") String publicBaseUrl,
		@DefaultValue Auth auth,
		@DefaultValue Crypto crypto,
		@DefaultValue Fal fal,
		@DefaultValue Storage storage,
		@DefaultValue Instagram instagram,
		@DefaultValue Worker worker,
		@DefaultValue Limits limits) {

	/**
	 * Supabase 로그인 토큰 검증. 새 Supabase 프로젝트는 비대칭 키(JWKS)를, 예전 프로젝트는 JWT secret(HS256)을 쓴다.
	 */
	public record Auth(String supabaseUrl, String jwtSecret, @DefaultValue("authenticated") String audience) {
	}

	/** 토큰·키 암호화 키. keys = {버전: base64(32바이트)}. currentVersion으로 암호화하고, 복호화는 저장된 버전으로 한다. */
	public record Crypto(Map<Integer, String> keys, @DefaultValue("1") int currentVersion, String urlSigningKey) {
	}

	/** fal.ai OpenAI 호환 LLM 엔드포인트. 키는 fal.ai 대시보드의 FAL_KEY. */
	public record Fal(
			@DefaultValue("https://fal.run/openrouter/router/openai/v1") String baseUrl,
			String apiKey,
			@DefaultValue("BASIC") String tier,
			@DefaultValue("120s") Duration timeout) {
	}

	/** type: local | supabase. 빈 값(.env에 이름만 있는 줄)은 기본값(local, ./data/storage, 버킷 adcheck)을 쓴다. 공백이 섞인 값은 고치지 않는다 (StorageConfig가 멈춘다) */
	public record Storage(
			@DefaultValue("local") String type,
			@DefaultValue("./data/storage") Path localDir,
			String supabaseUrl,
			String serviceRoleKey,
			@DefaultValue("adcheck") String bucket) {

		public Storage {
			type = type == null || type.isEmpty() ? "local" : type;
			localDir = localDir == null ? Path.of("./data/storage") : localDir;
			bucket = bucket == null || bucket.isBlank() ? "adcheck" : bucket;
		}
	}

	/** @param appReturnUrl 앱에서 연결을 시작했을 때 끝나고 돌아갈 앱 주소 (요청에서 받지 않고 여기서만 정한다) */
	public record Instagram(
			String appId,
			String appSecret,
			String redirectUri,
			@DefaultValue("https://graph.instagram.com") String graphUrl,
			@DefaultValue("v23.0") String graphVersion,
			@DefaultValue("adcheck://instagram/connected") String appReturnUrl) {
	}

	public record Worker(@DefaultValue("true") boolean enabled, @DefaultValue("2s") Duration pollInterval) {
	}

	public record Limits(@DefaultValue("20") int dailyGenerations, @DefaultValue("2") int maxRetries) {
	}
}
