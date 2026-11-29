package app.adcheck.notification.adapter.out.fcm;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import app.adcheck.notification.application.port.PushSender;

import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * FCM(HTTP v1)으로 폰 알림 보내기. 서비스 계정 키(FIREBASE_SERVICE_ACCOUNT)가 없으면 아무것도 보내지 않는다.
 * 서비스 계정 키로 구글 접근 토큰(1시간)을 받아 두고, 기기마다 한 건씩 보낸다.
 */
@Component
public class FcmSender implements PushSender {

	private static final Logger log = LoggerFactory.getLogger(FcmSender.class);

	static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
	static final String SEND_URL = "https://fcm.googleapis.com/v1/projects/{project}/messages:send";
	/** backend/.env는 properties로 읽혀 JSON 안의 \n이 진짜 줄바꿈이 된다. 그래도 읽게 한다 */
	private static final JsonMapper JSON = JsonMapper.builder().enable(JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS).build();

	/** 서비스 계정 키에서 쓰는 값 */
	record Account(String projectId, String clientEmail, String privateKeyId, RSAPrivateKey key, String tokenUri) {
	}

	private record AccessToken(String value, Instant expiresAt) {
	}

	private final Account account;
	private final RestClient http;
	private AccessToken token;

	/** @param serviceAccount 서비스 계정 JSON 한 줄, 또는 그 JSON을 base64로 바꾼 값 */
	@Autowired
	public FcmSender(@Value("${adcheck.push.firebase-service-account:}") String serviceAccount, RestClient.Builder builder) {
		this(parse(serviceAccount), builder.clone().requestFactory(timeouts()).build());
	}

	private FcmSender(Account account, RestClient http) {
		this.account = account;
		this.http = http;
		if (account == null) log.info("폰 알림 꺼짐 (FIREBASE_SERVICE_ACCOUNT 없음)");
		else log.info("폰 알림 켜짐 (Firebase 프로젝트 {})", account.projectId());
	}

	/** 시험용: 시간 제한 없이 받은 builder 그대로 (MockRestServiceServer) */
	static FcmSender of(String serviceAccount, RestClient.Builder builder) {
		return new FcmSender(parse(serviceAccount), builder.build());
	}

	@Override
	public boolean enabled() {
		return account != null;
	}

	@Override
	public Result send(String deviceToken, Push push) {
		if (account == null) return Result.OFF;
		var message = Map.of("message", Map.of(
				"token", deviceToken,
				"notification", Map.of("title", push.title(), "body", push.body()),
				"data", push.data()));
		try {
			http.post().uri(SEND_URL, account.projectId())
					.header("Authorization", "Bearer " + accessToken())
					.contentType(MediaType.APPLICATION_JSON)
					.body(message)
					.retrieve().toBodilessEntity();
			return Result.SENT;
		} catch (HttpClientErrorException e) {
			// 404 UNREGISTERED: 앱을 지웠거나 토큰이 바뀜. 400은 토큰이 잘못됐을 때만 (메시지 모양이 틀린 건 우리 문제라 지우지 않는다)
			if (e.getStatusCode() == HttpStatus.NOT_FOUND
					|| e.getStatusCode() == HttpStatus.BAD_REQUEST && e.getResponseBodyAsString().contains("registration token")) {
				return Result.INVALID_TOKEN;
			}
			if (e.getStatusCode() == HttpStatus.UNAUTHORIZED) clearToken();
			log.warn("폰 알림 실패 {}: {}", e.getStatusCode(), e.getResponseBodyAsString());
			return Result.FAILED;
		} catch (RestClientException | JOSEException e) {
			log.warn("폰 알림 실패: {}", e.getMessage());
			return Result.FAILED;
		}
	}

	/** 구글 접근 토큰: 서비스 계정 키로 서명한 JWT를 바꿔 받는다. 끝나기 1분 전까지 다시 쓴다 */
	private synchronized String accessToken() throws JOSEException {
		Instant now = Instant.now();
		if (token != null && now.isBefore(token.expiresAt().minusSeconds(60))) return token.value();
		var claims = new JWTClaimsSet.Builder()
				.issuer(account.clientEmail())
				.audience(account.tokenUri())
				.claim("scope", SCOPE)
				.issueTime(Date.from(now))
				.expirationTime(Date.from(now.plusSeconds(3600)))
				.build();
		var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(account.privateKeyId())
				.type(JOSEObjectType.JWT).build(), claims);
		jwt.sign(new RSASSASigner(account.key()));
		var form = new LinkedMultiValueMap<String, String>();
		form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
		form.add("assertion", jwt.serialize());
		Map<String, Object> res = http.post().uri(account.tokenUri())
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {
				});
		if (res == null || res.get("access_token") == null) throw new RestClientException("구글 접근 토큰을 받지 못했습니다");
		long seconds = res.get("expires_in") instanceof Number n ? n.longValue() : 3600;
		token = new AccessToken(String.valueOf(res.get("access_token")), now.plusSeconds(seconds));
		return token.value();
	}

	private synchronized void clearToken() {
		token = null;
	}

	/** 비었으면 null(알림 끔). 읽을 수 없는 키도 서버는 그대로 띄우고 알림만 끈다 */
	static Account parse(String raw) {
		if (raw == null || raw.isBlank()) return null;
		try {
			String text = raw.strip();
			if (!text.startsWith("{")) text = new String(Base64.getMimeDecoder().decode(text), StandardCharsets.UTF_8);
			JsonNode n = JSON.readTree(text);
			String project = n.path("project_id").asString();
			String email = n.path("client_email").asString();
			String pem = n.path("private_key").asString();
			if (project.isBlank() || email.isBlank() || pem.isBlank()) {
				log.error("폰 알림 꺼짐: 서비스 계정 키에 project_id·client_email·private_key가 없습니다");
				return null;
			}
			String body = pem.replace("\\n", "\n").replaceAll("-----[A-Z ]+-----", "");
			var key = (RSAPrivateKey) KeyFactory.getInstance("RSA")
					.generatePrivate(new PKCS8EncodedKeySpec(Base64.getMimeDecoder().decode(body)));
			String tokenUri = n.path("token_uri").asString();
			return new Account(project, email, n.path("private_key_id").asString(), key,
					tokenUri.isBlank() ? "https://oauth2.googleapis.com/token" : tokenUri);
		} catch (Exception e) {
			log.error("폰 알림 꺼짐: 서비스 계정 키를 읽지 못했습니다 ({})", e.getClass().getSimpleName());
			return null;
		}
	}

	private static JdkClientHttpRequestFactory timeouts() {
		var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		factory.setReadTimeout(Duration.ofSeconds(10));
		return factory;
	}
}
