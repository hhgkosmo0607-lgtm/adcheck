package app.adcheck.dev;

import java.nio.file.Path;

import javax.sql.DataSource;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import app.adcheck.page.adapter.out.stock.PexelsPhotos;
import app.adcheck.page.application.port.StockPhotos;
import app.adcheck.platform.ai.ChatLlmClient;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmRouter;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.DemoStockPhotos;
import app.adcheck.support.EmbeddedDatabase;

@TestConfiguration(proxyBeanMethods = false)
class DevConfig {

	@Bean
	DataSource dataSource(@Value("${adcheck.dev.database-dir:data/pg}") String dir,
			@Value("${adcheck.dev.database-port:54329}") int port) {
		// 작업 폴더를 함께 띄울 때 원래 개발 서버의 DB와 포트가 겹치지 않게 한다.
		return EmbeddedDatabase.persistent(Path.of(dir), port);
	}

	@Bean
	@Primary
	StockPhotos devStockPhotos(LlmClient llm, PexelsPhotos pexels) {
		return llm instanceof DemoLlmClient ? new DemoStockPhotos() : pexels;
	}

	@Bean
	@Primary
	LlmClient devLlm(ChatLlmClient real, ObjectProvider<LlmRouter> routed,
			@Value("${adcheck.llm.cli-model:}") String cliModel,
			@Value("${adcheck.llm.cli-other-model:}") String cliOther,
			@Value("${adcheck.llm.mailbox-dir:}") String mailbox) {
		// 질문을 폴더에 적고 답 파일을 기다린다 (옆의 AI 세션이나 사람이 답한다)
		if (!mailbox.isBlank()) {
			LoggerFactory.getLogger(DevConfig.class).warn("AI 호출을 폴더({})의 질문·답 파일로 주고받습니다. 개발 확인용입니다", mailbox);
			return new MailboxLlmClient(Path.of(mailbox.strip()));
		}
		// 이 컴퓨터의 구독 명령줄로 실제 글 품질을 본다 (개발 서버 전용, 예: claude/opus)
		// cli-other-model을 주면 글쓰기(기획·문구) 밖의 단계(검수·사진·뽑기·디자인)는 그쪽(예: codex/모델)이 맡는다
		if (!cliModel.isBlank()) {
			String other = cliOther.isBlank() ? null : cliOther.strip();
			LoggerFactory.getLogger(DevConfig.class).warn("구독 명령줄 AI(글쓰기 {}, 나머지 {})로 동작합니다. 개발 확인용입니다",
					cliModel, other == null ? cliModel : other);
			return new CliLlmClient(cliModel.strip(), other);
		}
		// 단계별 경로(LLM_PROVIDER=routed)가 켜져 있고 부를 수 있는 제공자가 있으면 그 경로를 쓴다
		LlmRouter router = routed.getIfAvailable();
		if (router != null && router.configured()) return router;
		if (router == null && real.configured()) return real;
		LoggerFactory.getLogger(DevConfig.class).warn("AI 키 없음 (fal.ai·OpenRouter·Gemini) → 가짜 AI(DemoLlmClient)로 동작합니다");
		return new DemoLlmClient();
	}
}
