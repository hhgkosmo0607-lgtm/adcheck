package app.briefly.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;

import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;

/** 설계서 15장: 필수·선택 동의를 따로 받고 버전을 남기며, 만 14세 미만은 막는다. */
@IntegrationTest
class ConsentTest extends ApiTest {

	@Test
	void newUserNeedsConsentUntilRequiredItemsAreAgreed() throws Exception {
		User u = newUser();
		assertThat(json(getAs(u, "/api/me/consents")).path("needsConsent").asBoolean()).isTrue();

		var res = json(postAs(u, "/api/me/consents", Map.of("terms", true, "privacy", true, "age14", true, "marketing", false))
				.andExpect(status().isOk()));
		assertThat(res.path("needsConsent").asBoolean()).isFalse();
		assertThat(res.path("marketing").asBoolean()).isFalse();
		assertThat(res.path("termsVersion").asString()).isEqualTo(app.briefly.account.domain.ConsentVersions.TERMS_VERSION);
	}

	@Test
	void marketingIsOptionalAndRecordedSeparately() throws Exception {
		User u = newUser();
		var res = json(postAs(u, "/api/me/consents", Map.of("terms", true, "privacy", true, "age14", true, "marketing", true)));
		assertThat(res.path("marketing").asBoolean()).isTrue();
	}

	@Test
	void missingRequiredItemOrUnder14IsRejected() throws Exception {
		User u = newUser();
		postAs(u, "/api/me/consents", Map.of("terms", true, "privacy", false, "age14", true, "marketing", true))
				.andExpect(status().isBadRequest());
		postAs(u, "/api/me/consents", Map.of("terms", true, "privacy", true, "age14", false, "marketing", false))
				.andExpect(status().isBadRequest());
		assertThat(json(getAs(u, "/api/me/consents")).path("needsConsent").asBoolean()).isTrue();
	}

	@Test
	void consentsAreSeparatedByUser() throws Exception {
		User a = newUser();
		User b = newUser();
		postAs(a, "/api/me/consents", Map.of("terms", true, "privacy", true, "age14", true, "marketing", true));
		assertThat(json(getAs(b, "/api/me/consents")).path("needsConsent").asBoolean()).isTrue();
	}
}
