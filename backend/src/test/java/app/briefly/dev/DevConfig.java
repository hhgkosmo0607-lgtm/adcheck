package app.briefly.dev;

import java.nio.file.Path;

import javax.sql.DataSource;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import app.briefly.platform.ai.ChatLlmClient;
import app.briefly.platform.ai.LlmClient;
import app.briefly.platform.ai.LlmRouter;
import app.briefly.support.DemoLlmClient;
import app.briefly.support.EmbeddedDatabase;

@TestConfiguration(proxyBeanMethods = false)
class DevConfig {

	@Bean
	DataSource dataSource(@Value("${briefly.dev.database-dir:data/pg}") String dir,
			@Value("${briefly.dev.database-port:54329}") int port) {
		// 작업 폴더를 함께 띄울 때 원래 개발 서버의 DB와 포트가 겹치지 않게 한다.
		return EmbeddedDatabase.persistent(Path.of(dir), port);
	}

	@Bean
	@Primary
	LlmClient devLlm(ChatLlmClient real, ObjectProvider<LlmRouter> routed) {
		// 단계별 경로(LLM_PROVIDER=routed)가 켜져 있고 부를 수 있는 제공자가 있으면 그 경로를 쓴다
		LlmRouter router = routed.getIfAvailable();
		if (router != null && router.configured()) return router;
		if (router == null && real.configured()) return real;
		LoggerFactory.getLogger(DevConfig.class).warn("AI 키 없음 (fal.ai·OpenRouter·Gemini) → 가짜 AI(DemoLlmClient)로 동작합니다");
		return new DemoLlmClient();
	}
}
