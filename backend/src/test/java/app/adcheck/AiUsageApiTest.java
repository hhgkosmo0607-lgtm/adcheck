package app.adcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.ApiTest;
import app.adcheck.support.IntegrationTest;

/** DB 저장·날짜 필터·API 사용자 분리를 함께 확인한다. */
@IntegrationTest
class AiUsageApiTest extends ApiTest {
	@Autowired AiUsageStore usage;

	@Test void ownerOnlyWithInclusiveDates() throws Exception {
		User a = newUser(), b = newUser();
		createBrand(a, "A");
		createBrand(b, "B");
		var user = new UserId(a.id());
		var call = new LlmUsage(Stage.BRIEF, "test", 12, 100, 60, new BigDecimal(".01"), 20);
		usage.record(user, null, null, null, List.of(call), Outcome.FAILED);
		assertThat(usage.list(user, null, null)).hasSize(1);
		assertThat(usage.list(new UserId(b.id()), null, null)).isEmpty();
		assertThat(usage.list(user, Instant.now().plusSeconds(60), null)).isEmpty();
		var today = LocalDate.now(ZoneOffset.UTC);
		var own = json(getAs(a, "/api/me/ai-usage?from={from}&to={to}", today, today).andExpect(status().isOk()));
		assertThat(own.size()).isEqualTo(1);
		assertThat(own.path(0).path("reasoningTokens").asInt()).isEqualTo(60);
		assertThat(own.path(0).path("outcome").asString()).isEqualTo("FAILED");
		assertThat(json(getAs(b, "/api/me/ai-usage")).size()).isZero();
		getAs(null, "/api/me/ai-usage").andExpect(status().isUnauthorized());
		getAs(a, "/api/me/ai-usage?from=2026-10-20&to=2026-10-19").andExpect(status().isBadRequest());
	}

	@Test void editsAndRepeatedIdenticalCallsStayDistinct() throws Exception {
		User a = newUser(); createBrand(a, "편집");
		var user = new UserId(a.id());
		var call = new LlmUsage(Stage.REVIEW, "test", 1, 2, null, 3);
		usage.recordEdit(user, null, null, null, List.of(call, call), Outcome.SUCCEEDED);
		var rows = usage.list(user, null, null);
		assertThat(rows).hasSize(2).allMatch(e -> e.editing());
		assertThat(json(getAs(a, "/api/me/ai-usage")).path(0).path("stage").asString()).isEqualTo("EDIT_REVIEW");
	}
}
