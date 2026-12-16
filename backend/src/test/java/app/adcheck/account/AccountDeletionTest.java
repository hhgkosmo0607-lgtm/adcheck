package app.adcheck.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;

import app.adcheck.platform.ai.ProviderSpend;

import app.adcheck.support.ApiTest;
import app.adcheck.support.IntegrationTest;
import app.adcheck.support.Samples;

/** 계정 삭제: 확인(confirm)이 있어야 지우고, 그 사용자의 데이터와 파일만 모두 지운다. 다시 불러도 된다. */
@IntegrationTest
class AccountDeletionTest extends ApiTest {

	@Test
	void deletesEverythingOfThatUserOnly() throws Exception {
		User u = newUser();
		String product = createProduct(u, "지울계정");
		addFact(u, product, "보온 12시간", "자체 시험");
		call(u, multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Samples.photo(Color.WHITE, Color.GRAY))))
				.andExpect(status().isCreated());
		postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO",
				"keyFactId", "fact_01")).andExpect(status().isCreated());
		postAs(u, "/api/me/consents", Map.of("terms", true, "privacy", true, "age14", true, "marketing", false))
				.andExpect(status().isOk());
		// 테스트 저장소는 build/test-storage (TestSettingsTest), 사진은 {userId}/ 아래
		Path files = Path.of("build/test-storage", u.id().toString());
		assertThat(files).exists();

		User other = newUser();
		String kept = createProduct(other, "남는계정");

		// 확인 없이는 지우지 않는다
		postAs(u, "/api/me/delete", Map.of()).andExpect(status().isBadRequest());
		postAs(u, "/api/me/delete", Map.of("confirm", false)).andExpect(status().isBadRequest());
		assertThat(json(getAs(u, "/api/brands")).size()).isEqualTo(1);

		postAs(u, "/api/me/delete", Map.of("confirm", true)).andExpect(status().isNoContent());
		assertThat(files).doesNotExist();
		// 같은 로그인 토큰으로 다시 들어오면 빈 사용자: 브랜드·광고·동의 기록이 없다
		assertThat(json(getAs(u, "/api/brands")).size()).isZero();
		assertThat(json(getAs(u, "/api/requests")).size()).isZero();
		assertThat(json(getAs(u, "/api/me/consents")).path("needsConsent").asBoolean()).isTrue();
		getAs(u, "/api/products/{id}", product).andExpect(status().isNotFound());
		// 다시 불러도 된다 (중간에 실패했을 때 남은 것을 마저 지우게)
		postAs(u, "/api/me/delete", Map.of("confirm", true)).andExpect(status().isNoContent());

		// 다른 사용자는 그대로
		assertThat(json(getAs(other, "/api/brands")).size()).isEqualTo(1);
		getAs(other, "/api/products/{id}", kept).andExpect(status().isOk());
	}

	@Autowired
	JdbcClient jdbc;

	@Autowired
	ProviderSpend spend;

	/** 탈퇴해도 이번 달 제공자 지출 합(지출 한도 판단)은 줄지 않는다. 남는 것은 제공자·달별 합뿐이고 사용자 번호는 없다 */
	@Test
	void deletedUsersSpendStaysInTheProviderTotal() throws Exception {
		// 지출 한도와 같은 달 경계 (ProviderBudget: UTC 1일 0시)
		Instant month = YearMonth.now(ZoneOffset.UTC).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC);
		String provider = "TEST_" + UUID.randomUUID();
		User u = newUser();
		getAs(u, "/api/brands").andExpect(status().isOk());
		usage(u, provider, "0.25", OffsetDateTime.now(ZoneOffset.UTC));
		usage(u, provider, "0.50", OffsetDateTime.now(ZoneOffset.UTC));
		// 지난달 기록은 이번 달 합에 들지 않는다
		usage(u, provider, "9", month.atOffset(ZoneOffset.UTC).minusSeconds(1));
		assertThat(spend.since(month).get(provider)).isEqualByComparingTo("0.75");

		postAs(u, "/api/me/delete", Map.of("confirm", true)).andExpect(status().isNoContent());
		assertThat(jdbc.sql("select count(*) from ai_usage where provider = :p").param("p", provider).query(Integer.class).single()).isZero();
		assertThat(spend.since(month).get(provider)).isEqualByComparingTo("0.75");
		// 다시 불러도 두 번 더하지 않는다
		postAs(u, "/api/me/delete", Map.of("confirm", true)).andExpect(status().isNoContent());
		assertThat(spend.since(month).get(provider)).isEqualByComparingTo("0.75");
		assertThat(spend.since(month.atOffset(ZoneOffset.UTC).minusMonths(1).toInstant()).get(provider)).isEqualByComparingTo("9.75");
		// 남는 표에는 사용자를 가리키는 칸이 없다
		assertThat(jdbc.sql("""
				select column_name from information_schema.columns where table_name = 'deleted_user_spend'
				""").query(String.class).list()).doesNotContain("user_id").noneMatch(c -> c.contains("user") || c.contains("email"));
	}

	private void usage(User u, String provider, String cost, OffsetDateTime at) {
		jdbc.sql("""
				insert into ai_usage (user_id, stage, model, cost_usd, duration_ms, outcome, provider, created_at)
				values (:u, 'COPY', 'm', :cost, 1, 'SUCCEEDED', :p, :at)
				""").param("u", u.id()).param("cost", new BigDecimal(cost)).param("p", provider).param("at", at).update();
	}
}
