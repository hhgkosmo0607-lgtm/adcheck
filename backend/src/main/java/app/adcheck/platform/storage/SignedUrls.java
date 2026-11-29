package app.adcheck.platform.storage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import app.adcheck.platform.config.AdcheckProperties;

/**
 * 잠깐만 열리는 파일 주소. 화면의 <img>와 인스타 게시가 로그인 헤더 없이 이미지를 가져갈 때 쓴다.
 * 주소 = /api/public/files/{path}?exp=...&sig=HMAC(path|exp)
 *
 * 화면용(url)과 인스타용(publicUrl)의 앞부분을 나눌 수 있다. 배포에서는 둘이 같고,
 * 로컬 화면은 browser-base-url을 쓰고, 공개 호스트로 접속한 기기는 public-base-url을 쓴다.
 */
@Component
public class SignedUrls {

	private final byte[] key;
	private final String publicBaseUrl;
	private final ImageBaseUrl imageBaseUrl;

	public SignedUrls(AdcheckProperties props, @Value("${adcheck.browser-base-url:}") String browserBaseUrl) {
		String k = props.crypto().urlSigningKey();
		if (k == null || k.isBlank()) {
			// 설정이 없으면 재시작할 때마다 바뀌는 키를 쓴다 (예전 주소는 무효가 됨)
			byte[] random = new byte[32];
			new SecureRandom().nextBytes(random);
			this.key = random;
		} else {
			this.key = k.getBytes(StandardCharsets.UTF_8);
		}
		this.publicBaseUrl = props.publicBaseUrl();
		this.imageBaseUrl = new ImageBaseUrl(publicBaseUrl,
				browserBaseUrl == null || browserBaseUrl.isBlank() ? publicBaseUrl : browserBaseUrl);
	}

	/** 화면(<img>)에 보여줄 주소 */
	public String url(String path, Duration ttl) {
		return build(imageBaseUrl.current(), path, ttl);
	}

	/** 인스타처럼 바깥 서버가 가져갈 주소. 인터넷에서 열려야 한다. */
	public String publicUrl(String path, Duration ttl) {
		return build(publicBaseUrl, path, ttl);
	}

	private String build(String base, String path, Duration ttl) {
		long exp = Instant.now().plus(ttl).getEpochSecond();
		return base + "/api/public/files/" + path + "?exp=" + exp + "&sig=" + sign(path, exp);
	}

	public boolean verify(String path, long exp, String sig) {
		if (Instant.now().getEpochSecond() > exp) return false;
		return MessageDigest.isEqual(sign(path, exp).getBytes(StandardCharsets.UTF_8),
				sig.getBytes(StandardCharsets.UTF_8));
	}

	private String sign(String path, long exp) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key, "HmacSHA256"));
			byte[] out = mac.doFinal((path + "|" + exp).getBytes(StandardCharsets.UTF_8));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(out);
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
