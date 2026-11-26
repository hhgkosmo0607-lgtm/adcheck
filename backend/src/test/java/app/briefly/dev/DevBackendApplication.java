package app.briefly.dev;

import org.springframework.boot.SpringApplication;

import app.briefly.BackendApplication;

/**
 * 로컬 개발 서버: ./gradlew bootTestRun
 * - 내장 PostgreSQL (data/pg, 포트 54329). Docker·Supabase 없이 돈다
 * - 가짜 로그인: POST /api/public/dev/login {"email": "..."} → 로그인 토큰
 * - AI 키(fal.ai·OpenRouter·Gemini)가 없으면 가짜 AI(DemoLlmClient)로 카피를 만든다
 */
public class DevBackendApplication {

	public static void main(String[] args) {
		SpringApplication.from(BackendApplication::main).with(DevConfig.class).withAdditionalProfiles("dev").run(args);
	}
}
