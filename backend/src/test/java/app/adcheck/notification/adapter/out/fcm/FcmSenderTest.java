package app.adcheck.notification.adapter.out.fcm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;


import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;

import app.adcheck.notification.application.port.PushSender;

/** FCM 보내기: 서비스 계정 키로 서명한 JWT로 접근 토큰을 받아 한 번만 쓰고, 기기마다 보낸다. 앱을 지운 기기는 알려 준다. */
class FcmSenderTest {

	static KeyPair keys;
	static String serviceAccount;

	@BeforeAll
	static void keys() throws Exception {
		var gen = KeyPairGenerator.getInstance("RSA");
		gen.initialize(2048);
		keys = gen.generateKeyPair();
		String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.UTF_8)).encodeToString(keys.getPrivate().getEncoded());
		// JSON 문자열 안의 줄바꿈은 \n 두 글자로
		String pem = ("-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n").replace("\n", "\\n");
		// 구글 콘솔에서 받는 키 파일 모양 (한 줄)
		serviceAccount = "{\"type\":\"service_account\",\"project_id\":\"p1\",\"private_key_id\":\"k1\",\"private_key\":\"" + pem
				+ "\",\"client_email\":\"push@p1.iam.gserviceaccount.com\",\"token_uri\":\"https://oauth2.googleapis.com/token\"}";
	}

	static final PushSender.Push PUSH = new PushSender.Push("광고가 완성됐어요", "결과를 확인해 보세요",
			Map.of("type", "AD_DONE", "requestId", "r1"));

	@Test
	void getsAccessTokenOnceThenSendsToEachDevice() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var fcm = FcmSender.of(serviceAccount, builder);
		assertThat(fcm.enabled()).isTrue();

		server.expect(requestTo("https://oauth2.googleapis.com/token")).andExpect(method(HttpMethod.POST))
				.andExpect(request -> {
					Map<String, String> form = form(((MockClientHttpRequest) request).getBodyAsString());
					assertThat(form.get("grant_type")).isEqualTo("urn:ietf:params:oauth:grant-type:jwt-bearer");
					try {
						SignedJWT jwt = SignedJWT.parse(form.get("assertion"));
						assertThat(jwt.verify(new RSASSAVerifier((RSAPublicKey) keys.getPublic()))).isTrue();
						assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("push@p1.iam.gserviceaccount.com");
						assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("https://oauth2.googleapis.com/token");
						assertThat(jwt.getJWTClaimsSet().getStringClaim("scope")).isEqualTo(FcmSender.SCOPE);
						assertThat(jwt.getHeader().getKeyID()).isEqualTo("k1");
					} catch (Exception e) {
						throw new AssertionError(e);
					}
				})
				.andRespond(withSuccess("{\"access_token\":\"ya29.t\",\"expires_in\":3599,\"token_type\":\"Bearer\"}",
						MediaType.APPLICATION_JSON));
		String send = "https://fcm.googleapis.com/v1/projects/p1/messages:send";
		server.expect(requestTo(send)).andExpect(header("Authorization", "Bearer ya29.t"))
				.andExpect(jsonPath("$.message.token").value("dev-1"))
				.andExpect(jsonPath("$.message.notification.title").value("광고가 완성됐어요"))
				.andExpect(jsonPath("$.message.data.type").value("AD_DONE"))
				.andExpect(jsonPath("$.message.data.requestId").value("r1"))
				.andRespond(withSuccess());
		// 접근 토큰은 다시 받지 않는다. 앱을 지운 기기는 404 UNREGISTERED
		server.expect(requestTo(send)).andExpect(jsonPath("$.message.token").value("dev-2"))
				.andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}"));
		server.expect(requestTo(send)).andExpect(jsonPath("$.message.token").value("dev-3"))
				.andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

		assertThat(fcm.send("dev-1", PUSH)).isEqualTo(PushSender.Result.SENT);
		assertThat(fcm.send("dev-2", PUSH)).isEqualTo(PushSender.Result.INVALID_TOKEN);
		assertThat(fcm.send("dev-3", PUSH)).isEqualTo(PushSender.Result.FAILED);
		server.verify();
	}

	@Test
	void readsKeyAsOneLineJsonBase64OrWithRealNewlines() {
		RestClient.Builder builder = RestClient.builder();
		assertThat(FcmSender.of(serviceAccount, builder).enabled()).isTrue();
		String base64 = Base64.getEncoder().encodeToString(serviceAccount.getBytes(StandardCharsets.UTF_8));
		assertThat(FcmSender.of(base64, builder).enabled()).isTrue();
		// backend/.env는 properties로 읽혀 \n이 진짜 줄바꿈이 된다
		assertThat(FcmSender.of(serviceAccount.replace("\\n", "\n"), builder).enabled()).isTrue();
	}

	@Test
	void offWithoutKeyOrWithBrokenKey() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var off = FcmSender.of("", builder);
		assertThat(off.enabled()).isFalse();
		assertThat(off.send("dev-1", PUSH)).isEqualTo(PushSender.Result.OFF);
		assertThat(FcmSender.of("{\"project_id\":\"p1\"}", builder).enabled()).isFalse();
		assertThat(FcmSender.of("not json", builder).enabled()).isFalse();
		server.verify();
	}

	private static Map<String, String> form(String body) {
		var out = new java.util.HashMap<String, String>();
		Arrays.stream(body.split("&")).map(kv -> kv.split("=", 2)).forEach(kv -> out.put(kv[0],
				URLDecoder.decode(kv.length > 1 ? kv[1] : "", StandardCharsets.UTF_8)));
		return out;
	}
}
