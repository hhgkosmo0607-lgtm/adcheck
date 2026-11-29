package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.ad.application.port.CardPainter;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;

/**
 * 오픈API에 나오지 않는 HTTP 오류 계약을 고정한다 (클린 아키텍처로 옮기는 동안 바뀌면 안 된다, docs/design/architecture.md 2-4).
 * 카드 다시 쓰기가 끝내 실패하면 422 + problems·warnings, AI가 응답하지 않으면 503.
 */
@IntegrationTest
@Import(ErrorContractTest.SwitchableAi.class)
class ErrorContractTest extends ApiTest {

	enum Mode {
		NORMAL, UNAVAILABLE, BROKEN
	}

	static volatile Mode mode = Mode.NORMAL;

	@TestConfiguration
	static class SwitchableAi {
		@Bean
		@Primary
		LlmClient switchableLlm() {
			var demo = new DemoLlmClient();
			return (LlmCall call) -> switch (mode) {
				case NORMAL -> demo.complete(call);
				case UNAVAILABLE -> throw new LlmException(LlmException.Kind.UNAVAILABLE, "시험용 장애");
				case BROKEN -> new LlmResult("JSON이 아닌 답", new LlmUsage(call.stage(), "test", 0, 0, java.math.BigDecimal.ZERO, 0));
			};
		}
	}

	@MockitoBean
	CardPainter renderer;

	@Autowired
	JobWorker worker;

	@AfterEach
	void reset() {
		mode = Mode.NORMAL;
	}

	@Test
	void rewriteFailuresKeepTheirStatusAndBody() throws Exception {
		when(renderer.render(any())).thenAnswer(inv -> ((RenderInput) inv.getArgument(0)).copy().cards().stream()
				.map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList());
		User u = newUser();
		String product = createProduct(u, "오류 계약");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		String requestId = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01", "cardCount", 5))).path("id").asString();
		while (worker.runOnce()) {
		}
		String contentId = json(getAs(u, "/api/requests/{id}", requestId)).path("content").path("id").asString();
		assertThat(contentId).isNotBlank();

		// AI가 응답하지 않으면 503, 화면에 보일 문장
		mode = Mode.UNAVAILABLE;
		JsonNode down = json(postAs(u, "/api/contents/{id}/rewrite", Map.of("card", 2), contentId)
				.andExpect(status().isServiceUnavailable()));
		assertThat(down.path("detail").asString()).startsWith("AI가 지금 응답하지 않습니다");

		// 다시 쓰기가 끝내 규칙을 통과하지 못하면 422, problems는 있고 warnings는 빈 목록
		mode = Mode.BROKEN;
		JsonNode failed = json(postAs(u, "/api/contents/{id}/rewrite", Map.of("card", 2), contentId)
				.andExpect(status().isUnprocessableContent()));
		assertThat(failed.path("detail").asString()).endsWith("요청을 바꿔 다시 시도하거나 직접 고쳐주세요");
		assertThat(failed.path("problems").size()).isPositive();
		assertThat(failed.path("warnings").isArray()).isTrue();
		assertThat(failed.path("warnings").size()).isZero();

		// 없는 결과물은 404, 잘못된 카드 번호는 400 (ProblemDetail detail)
		mode = Mode.NORMAL;
		postAs(u, "/api/contents/{id}/rewrite", Map.of("card", 2), java.util.UUID.randomUUID().toString())
				.andExpect(status().isNotFound());
		JsonNode bad = json(postAs(u, "/api/contents/{id}/rewrite", Map.of("card", 99), contentId)
				.andExpect(status().isBadRequest()));
		assertThat(bad.path("detail").asString()).contains("없는 카드");
	}
}
