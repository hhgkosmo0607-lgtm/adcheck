package app.briefly.account.adapter.out.supabase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Supabase 로그인 계정 지우기: 관리자 API를 서비스 키로 부르고, 이미 없으면 지운 것으로 본다. 설정이 없으면 부르지 않는다. */
class SupabaseAccountsTest {

	@Test
	void deletesWithServiceKeyAndTreatsMissingAsDone() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var accounts = new SupabaseAccounts("https://x.supabase.co", "service-key", builder);
		UUID id = UUID.randomUUID();

		server.expect(requestTo("https://x.supabase.co/auth/v1/admin/users/" + id)).andExpect(method(HttpMethod.DELETE))
				.andExpect(header("Authorization", "Bearer service-key")).andExpect(header("apikey", "service-key"))
				.andRespond(withSuccess());
		server.expect(requestTo("https://x.supabase.co/auth/v1/admin/users/" + id))
				.andRespond(withStatus(HttpStatus.NOT_FOUND));

		assertThat(accounts.delete(id)).isTrue();
		assertThat(accounts.delete(id)).isTrue();
		server.verify();
	}

	@Test
	void skipsWithoutSupabaseSettings() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		assertThat(new SupabaseAccounts("", "service-key", builder).delete(UUID.randomUUID())).isFalse();
		assertThat(new SupabaseAccounts("https://x.supabase.co", null, builder).delete(UUID.randomUUID())).isFalse();
		server.verify();
	}
}
