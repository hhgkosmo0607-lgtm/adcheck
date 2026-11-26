package app.briefly.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;
import app.briefly.support.Samples;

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
}
