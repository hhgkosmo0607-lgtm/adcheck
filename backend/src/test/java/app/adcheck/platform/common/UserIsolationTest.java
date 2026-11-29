package app.adcheck.platform.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;

import app.adcheck.support.ApiTest;
import app.adcheck.support.IntegrationTest;

/** B 확인(서버 뼈대): 로그인 토큰 없이는 API가 거절되고, 계정 두 개가 서로의 브랜드를 볼 수 없다. */
@IntegrationTest
class UserIsolationTest extends ApiTest {

	@Test
	void apiRejectsRequestsWithoutToken() throws Exception {
		mvc.perform(get("/api/brands")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
	}

	@Test
	void apiRejectsForgedToken() throws Exception {
		var id = java.util.UUID.randomUUID();
		String forged = app.adcheck.support.TestTokens.issue("another-secret-another-secret-another-secret-0", id, "x@y");
		mvc.perform(get("/api/brands").header("Authorization", "Bearer " + forged)).andExpect(status().isUnauthorized());
	}

	@Test
	void usersCannotSeeEachOthersData() throws Exception {
		User a = newUser();
		User b = newUser();
		String productA = createProduct(a, "A브랜드");
		addFact(a, productA, "보온 12시간", "자체 시험");
		String brandA = json(getAs(a, "/api/brands")).path(0).path("id").asString();
		String factId = json(getAs(a, "/api/products/{id}", productA)).path("facts").path(0).path("id").asString();
		String requestA = json(postAs(a, "/api/requests", Map.of("productId", productA, "text", "텀블러 광고 만들어줘")))
				.path("id").asString();

		// B에게 A의 데이터는 목록에도, 직접 주소로도 보이지 않는다
		assertThat(json(getAs(b, "/api/brands")).size()).isZero();
		assertThat(json(getAs(b, "/api/requests")).size()).isZero();
		getAs(b, "/api/brands/{id}", brandA).andExpect(status().isNotFound());
		putAs(b, "/api/brands/{id}", Map.of("name", "탈취"), brandA).andExpect(status().isNotFound());
		getAs(b, "/api/brands/{id}/products", brandA).andExpect(status().isNotFound());
		postAs(b, "/api/brands/{id}/products", Map.of("name", "끼워넣기"), brandA).andExpect(status().isNotFound());
		getAs(b, "/api/products/{id}", productA).andExpect(status().isNotFound());
		putAs(b, "/api/products/{id}", Map.of("name", "변조"), productA).andExpect(status().isNotFound());
		postAs(b, "/api/products/{id}/facts", Map.of("content", "가짜 사실"), productA).andExpect(status().isNotFound());
		putAs(b, "/api/products/{id}/facts/{f}", Map.of("content", "변조"), productA, factId).andExpect(status().isNotFound());
		call(b, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.delete("/api/products/{id}/facts/{f}", productA, factId)).andExpect(status().isNotFound());
		getAs(b, "/api/requests/{id}", requestA).andExpect(status().isNotFound());
		postAs(b, "/api/requests/{id}/answers", Map.of("answers", Map.of("GOAL", "PURCHASE")), requestA)
				.andExpect(status().isNotFound());
		postAs(b, "/api/requests", Map.of("productId", productA, "text", "남의 제품으로")).andExpect(status().isNotFound());

		// A의 데이터는 그대로다
		assertThat(json(getAs(a, "/api/brands/{id}", brandA)).path("brand").path("name").asString()).isEqualTo("A브랜드");
		var detail = json(getAs(a, "/api/products/{id}", productA));
		assertThat(detail.path("product").path("name").asString()).isEqualTo("A브랜드 텀블러");
		assertThat(detail.path("facts").path(0).path("content").asString()).isEqualTo("보온 12시간");
	}
}
