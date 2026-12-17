package app.adcheck.platform.health;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import app.adcheck.support.IntegrationTest;

/** 상태 확인 주소는 로그인 없이 열리고, 안쪽 정보 없이 상태 한 낱말만 돌려준다. */
@IntegrationTest
class HealthApiTest {

	@Autowired
	MockMvc mvc;

	@Test
	void answersWithoutLoginWhenDatabaseIsReachable() throws Exception {
		mvc.perform(get("/api/public/health"))
				.andExpect(status().isOk())
				.andExpect(content().json("{\"status\":\"ok\"}", JsonCompareMode.STRICT));
	}
}
