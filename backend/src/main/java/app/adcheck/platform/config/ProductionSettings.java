package app.adcheck.platform.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

/**
 * 운영 설정 검사. ADCHECK_ENV=production이면 시작할 때 꼭 필요한 설정이 빠졌거나 개발용인지 본다 (docs/deploy.md).
 * ADCHECK_ENV를 비우거나 development로 두면 개발로 보고 아무것도 검사하지 않는다 (개발 서버·테스트에 영향 없음).
 * 문제를 알릴 때는 환경 변수 이름과 이유만 쓴다. 설정 값은 어떤 경우에도 쓰지 않는다 (원인 예외도 붙이지 않는다).
 * 검사는 실제 설정이 받을 값 그대로를 본다: 앞뒤 공백이 있으면 고치지 않고 문제로 알린다.
 * 단계마다 부를 AI 제공자가 있는지는 DB의 경로표가 필요해서 서버가 뜬 뒤 LlmRouter가 본다.
 */
public final class ProductionSettings {

	private static final String PRODUCTION = "production";
	private static final String DEVELOPMENT = "development";
	private static final int MIN_SIGNING_KEY_LENGTH = 32;
	private static final String BARE_ORIGIN = "https://도메인[:포트]만 적어야 합니다 (경로·?·#·사용자 정보 없이. 브라우저가 보내는 Origin과 같아야 CORS가 통과합니다)";
	/** 개발 서버(application-dev.yml)·테스트(application-test.yml)에 적힌 값. 운영에서 쓰면 누구나 아는 키가 된다 */
	private static final Set<String> DEVELOPMENT_SECRETS = Set.of(
			"dev-secret-dev-secret-dev-secret-0123456789",
			"test-secret-test-secret-test-secret-0123456789",
			"dev-url-signing-key",
			"test-url-signing-key");
	/** 개발·테스트의 암호화 키. 글자가 아니라 푼 바이트로 비교한다 (패딩만 뺀 값도 같은 키로 풀리므로) */
	private static final List<byte[]> DEVELOPMENT_ENC_KEYS = Stream.of(
			"ZGV2LWtleS1kZXYta2V5LWRldi1rZXktZGV2LWtleTE=",
			"MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
			"YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXphYmNkZWY=").map(Base64.getDecoder()::decode).toList();

	private final Environment env;
	private final List<String> problems = new ArrayList<>();
	/** 해석되지 않는 ${...}를 만났는지. 만났으면 설정 클래스로 묶지 않는다 (묶을 때 예외에 값이 섞인다) */
	private boolean unresolved;

	private ProductionSettings(Environment env) {
		this.env = env;
	}

	/** 운영인데 문제가 있으면 문제를 모두 적어 시작을 멈춘다 */
	public static void check(Environment env) {
		List<String> found = problems(env);
		if (found.isEmpty()) return;
		throw new IllegalStateException("운영 설정에 문제가 있어 서버를 시작하지 않습니다 (docs/deploy.md 환경 변수 표 참고):\n - "
				+ String.join("\n - ", found));
	}

	/** ADCHECK_ENV 값이 운영인지 (시작 뒤 검사가 쓴다) */
	public static boolean isProduction(String mode) {
		return mode != null && mode.strip().equalsIgnoreCase(PRODUCTION);
	}

	/** "환경 변수 이름: 이유" 목록. 운영이 아니면 빈 목록 */
	public static List<String> problems(Environment env) {
		var check = new ProductionSettings(env);
		String mode = check.value("adcheck.env", "ADCHECK_ENV").toLowerCase(Locale.ROOT);
		if (!check.problems.isEmpty()) return List.copyOf(check.problems); // ADCHECK_ENV 자체가 잘못 적힘
		if (mode.isEmpty() || mode.equals(DEVELOPMENT)) return List.of();
		if (!mode.equals(PRODUCTION)) {
			return List.of("ADCHECK_ENV: production 또는 development만 쓸 수 있습니다 (비우면 개발)");
		}
		check.database();
		check.login();
		check.keys();
		check.addresses();
		check.storage();
		check.ai();
		check.instagram();
		return List.copyOf(check.problems);
	}

	private void database() {
		String url = value("spring.datasource.url", "DATABASE_URL");
		if (url.isEmpty()) problem("DATABASE_URL", "비어 있습니다");
		else if (!url.startsWith("jdbc:postgresql:")) problem("DATABASE_URL", "jdbc:postgresql: 로 시작해야 합니다");
		required("spring.datasource.username", "DATABASE_USER");
		required("spring.datasource.password", "DATABASE_PASSWORD");
		if (Arrays.stream(env.getActiveProfiles()).anyMatch(p -> p.equals("dev") || p.equals("test"))) {
			problem("SPRING_PROFILES_ACTIVE", "개발·테스트 프로필(dev, test)을 켜면 안 됩니다");
		}
	}

	private void login() {
		publicBase("adcheck.auth.supabase-url", "SUPABASE_URL");
		if (DEVELOPMENT_SECRETS.contains(value("adcheck.auth.jwt-secret", "SUPABASE_JWT_SECRET"))) {
			problem("SUPABASE_JWT_SECRET", "개발용 값입니다. 비우거나(새 Supabase 프로젝트) 프로젝트의 값을 넣으세요");
		}
	}

	private void keys() {
		String enc = value("adcheck.crypto.keys.1", "ADCHECK_ENC_KEY_V1");
		if (enc.isEmpty()) problem("ADCHECK_ENC_KEY_V1", "비어 있습니다");
		else if (isDevelopmentEncryptionKey(enc)) problem("ADCHECK_ENC_KEY_V1", "개발용 값입니다");
		else if (decodedLength(enc) != 32) problem("ADCHECK_ENC_KEY_V1", "base64로 적은 32바이트여야 합니다 (openssl rand -base64 32)");
		String signing = value("adcheck.crypto.url-signing-key", "ADCHECK_URL_SIGNING_KEY");
		if (signing.isEmpty()) problem("ADCHECK_URL_SIGNING_KEY", "비어 있습니다");
		else if (DEVELOPMENT_SECRETS.contains(signing)) problem("ADCHECK_URL_SIGNING_KEY", "개발용 값입니다");
		else if (signing.length() < MIN_SIGNING_KEY_LENGTH) {
			problem("ADCHECK_URL_SIGNING_KEY", MIN_SIGNING_KEY_LENGTH + "글자 이상이어야 합니다 (openssl rand -base64 32)");
		}
	}

	private void addresses() {
		// 브라우저 Origin과 그대로 비교되고, 뒤에 경로를 붙여 쓰기도 한다 (InstagramController)
		if (publicHttps("adcheck.web-origin", "WEB_ORIGIN") && !PublicAddress.isBareOrigin(value("adcheck.web-origin", "WEB_ORIGIN"), false)) {
			problem("WEB_ORIGIN", BARE_ORIGIN);
		}
		publicBase("adcheck.public-base-url", "PUBLIC_BASE_URL");
		if (!value("adcheck.browser-base-url", "ADCHECK_BROWSER_BASE_URL").isEmpty()) {
			publicBase("adcheck.browser-base-url", "ADCHECK_BROWSER_BASE_URL");
		}
		for (String origin : value("adcheck.cors-extra-origins", "ADCHECK_CORS_EXTRA_ORIGINS").split(",")) {
			if (origin.isBlank()) continue;
			if (!PublicAddress.isPublicHttps(origin.strip())) {
				problem("ADCHECK_CORS_EXTRA_ORIGINS", "https이고 localhost·내부 주소가 아니어야 합니다 (운영에서는 보통 비웁니다)");
				break;
			}
			// 끝의 / 하나는 Spring CORS가 떼고 비교하므로 받는다
			if (!PublicAddress.isBareOrigin(origin.strip(), true)) {
				problem("ADCHECK_CORS_EXTRA_ORIGINS", BARE_ORIGIN);
				break;
			}
		}
	}

	private void storage() {
		String type = value("adcheck.storage.type", "STORAGE_TYPE");
		if (!type.equals("supabase")) {
			// local이면 컨테이너를 새로 띄울 때 올린 파일이 사라진다
			problem("STORAGE_TYPE", "supabase여야 합니다 (local은 컨테이너가 바뀌면 파일이 사라집니다)");
			return;
		}
		publicBase("adcheck.storage.supabase-url", "SUPABASE_URL");
		required("adcheck.storage.service-role-key", "SUPABASE_SERVICE_ROLE_KEY");
	}

	private void ai() {
		// 구독 명령줄·우체통은 개발 서버(bootTestRun)에만 있다. 운영 이미지에서 켜려 했다면 설정이 잘못된 것이다
		if (!value("adcheck.llm.cli-model", "ADCHECK_LLM_CLI_MODEL").isEmpty()) {
			problem("ADCHECK_LLM_CLI_MODEL", "개발 확인용 AI 경로(구독 명령줄)입니다. 비우세요");
		}
		if (!value("adcheck.llm.mailbox-dir", "ADCHECK_LLM_MAILBOX_DIR").isEmpty()) {
			problem("ADCHECK_LLM_MAILBOX_DIR", "개발 확인용 AI 경로(우체통)입니다. 비우세요");
		}
		String provider = value("adcheck.llm.provider", "LLM_PROVIDER").toLowerCase(Locale.ROOT);
		switch (provider.isEmpty() ? "auto" : provider) {
			case "routed" -> routedKeys();
			case "auto" -> {
				boolean fal = has("adcheck.fal.api-key", "FAL_KEY");
				boolean openRouter = has("adcheck.openrouter.api-key", "OPENROUTER_API_KEY");
				boolean gemini = has("adcheck.gemini.api-key", "GEMINI_API_KEY");
				if (!fal && !openRouter && !gemini) {
					problem("LLM_PROVIDER", "쓸 AI 키가 없습니다 (FAL_KEY, OPENROUTER_API_KEY, GEMINI_API_KEY 중 하나, 또는 LLM_PROVIDER=routed)");
				}
			}
			case "fal" -> required("adcheck.fal.api-key", "FAL_KEY");
			case "openrouter" -> required("adcheck.openrouter.api-key", "OPENROUTER_API_KEY");
			case "gemini" -> required("adcheck.gemini.api-key", "GEMINI_API_KEY");
			default -> problem("LLM_PROVIDER", "fal, openrouter, gemini, auto, routed 중 하나여야 합니다");
		}
	}

	/**
	 * routed: 실제 설정 클래스로 묶어 같은 기본값 규칙(빈 ANTHROPIC_MODEL·OPENAI_BASE_URL은 기본값)을 쓴다.
	 * 제공자가 하나는 있는지만 본다. 단계마다 부를 곳이 있는지는 LlmRouter가 서버가 뜬 뒤 본다.
	 */
	private void routedKeys() {
		for (String[] v : new String[][] { { "adcheck.anthropic.api-key", "ANTHROPIC_API_KEY" }, { "adcheck.anthropic.model", "ANTHROPIC_MODEL" },
				{ "adcheck.openai.api-key", "OPENAI_API_KEY" }, { "adcheck.openai.model", "OPENAI_MODEL" }, { "adcheck.openai.base-url", "OPENAI_BASE_URL" },
				{ "adcheck.gpu.base-url", "GPU_LLM_BASE_URL" }, { "adcheck.gpu.model", "GPU_LLM_MODEL" } }) {
			value(v[0], v[1]);
		}
		if (unresolved) return;
		AnthropicProperties anthropic;
		OpenAiProperties openAi;
		GpuProperties gpu;
		try {
			var binder = Binder.get(env);
			anthropic = binder.bindOrCreate("adcheck.anthropic", AnthropicProperties.class);
			openAi = binder.bindOrCreate("adcheck.openai", OpenAiProperties.class);
			gpu = binder.bindOrCreate("adcheck.gpu", GpuProperties.class);
		} catch (RuntimeException e) {
			// 원인 예외에 값이 섞일 수 있어 붙이지 않는다
			problem("LLM_PROVIDER", "AI 제공자 설정(ANTHROPIC_*, OPENAI_*, GPU_LLM_*)을 읽지 못했습니다. 값의 모양을 확인하세요");
			return;
		}
		providerAddress(anthropic.baseUrl(), "ANTHROPIC_BASE_URL");
		providerAddress(openAi.baseUrl(), "OPENAI_BASE_URL");
		providerAddress(gpu.baseUrl(), "GPU_LLM_BASE_URL");
		boolean claude = filled(anthropic.apiKey()) && filled(anthropic.model());
		boolean openAiReady = filled(openAi.apiKey()) && filled(openAi.model()) && filled(openAi.baseUrl());
		boolean gpuReady = filled(gpu.baseUrl()) && filled(gpu.model());
		if (!claude && !openAiReady && !gpuReady) {
			problem("LLM_PROVIDER", "routed인데 부를 수 있는 제공자가 없습니다 (ANTHROPIC_API_KEY, OPENAI_API_KEY+OPENAI_MODEL, "
					+ "GPU_LLM_BASE_URL+GPU_LLM_MODEL 중 하나)");
		}
	}

	private void instagram() {
		if (value("adcheck.instagram.app-id", "INSTAGRAM_APP_ID").isEmpty()) return;
		required("adcheck.instagram.app-secret", "INSTAGRAM_APP_SECRET");
		publicHttps("adcheck.instagram.redirect-uri", "INSTAGRAM_REDIRECT_URI");
	}

	private void required(String key, String name) {
		if (value(key, name).isEmpty()) problem(name, "비어 있습니다");
	}

	private boolean has(String key, String name) {
		return !value(key, name).isEmpty();
	}

	/** @return 비어 있지 않고 공개 https이면 true */
	private boolean publicHttps(String key, String name) {
		String url = value(key, name);
		if (url.isEmpty()) problem(name, "비어 있습니다");
		else if (!PublicAddress.isPublicHttps(url)) problem(name, "https이고 localhost·내부 주소가 아니어야 합니다");
		else return true;
		return false;
	}

	/** 뒤에 경로를 붙여 쓰는 공개 기본 주소 */
	private void publicBase(String key, String name) {
		if (publicHttps(key, name) && !PublicAddress.isCleanBase(value(key, name))) {
			problem(name, "?·#·사용자 정보 없이, 끝에 / 없이 적어야 합니다 (경로는 됩니다)");
		}
	}

	/** AI 제공자 주소: 내부망·http도 되지만 호스트가 있는 절대 주소여야 한다 */
	private void providerAddress(String url, String name) {
		if (filled(url) && !PublicAddress.isAbsoluteHttp(url)) problem(name, "http:// 또는 https://로 시작하고 호스트가 있는 주소여야 합니다");
	}

	/** 변수마다 처음 찾은 이유 하나만 적는다 (예: ${...}를 못 풀면 "비어 있음"은 덧붙이지 않는다) */
	private void problem(String name, String why) {
		if (problems.stream().noneMatch(p -> p.startsWith(name + ": "))) problems.add(name + ": " + why);
	}

	/**
	 * 설정 값. 앞뒤 공백이 있으면 문제로 알리고(실제 설정은 공백째 받으므로) 공백을 뺀 값으로 나머지를 본다.
	 * 해석되지 않는 ${...}가 있으면 Spring 예외 메시지에 값 원문이 들어 있으므로, 예외를 버리고 이름만 알린다.
	 */
	private String value(String key, String name) {
		String v;
		try {
			v = env.getProperty(key);
		} catch (RuntimeException e) {
			unresolved = true;
			problem(name, "해석할 수 없는 ${...}가 들어 있습니다 (값에 $ 를 쓰려면 다른 글자로 바꾸세요)");
			return "";
		}
		if (v == null) return "";
		if (!v.isEmpty() && !v.equals(v.strip())) problem(name, "값 앞뒤에 공백이 있습니다");
		return v.strip();
	}

	private static boolean filled(String s) {
		return s != null && !s.isBlank();
	}

	private static boolean isDevelopmentEncryptionKey(String b64) {
		try {
			byte[] raw = Base64.getDecoder().decode(b64);
			return DEVELOPMENT_ENC_KEYS.stream().anyMatch(dev -> Arrays.equals(dev, raw));
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	private static int decodedLength(String b64) {
		try {
			return Base64.getDecoder().decode(b64).length;
		} catch (IllegalArgumentException e) {
			return -1;
		}
	}
}
