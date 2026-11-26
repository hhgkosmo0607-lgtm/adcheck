package app.briefly.platform.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import app.briefly.platform.config.BrieflyProperties;

/**
 * 인스타 토큰·OpenRouter 키 암호화 (AES-256-GCM).
 * 암호화 키는 DB가 아닌 서버 환경 설정에 있다. 키 버전을 같이 저장해 키를 바꿀 수 있게 한다.
 * 복호화한 값은 로그·오류 메시지에 남기지 않는다. 로그에는 last4()만 쓴다.
 */
@Component
public class TokenCipher {

	private static final int IV_BYTES = 12;
	private static final int TAG_BITS = 128;

	private final Map<Integer, SecretKey> keys = new HashMap<>();
	private final int currentVersion;
	private final SecureRandom random = new SecureRandom();

	public TokenCipher(BrieflyProperties props) {
		var c = props.crypto();
		if (c.keys() != null) {
			c.keys().forEach((version, b64) -> {
				byte[] raw = Base64.getDecoder().decode(b64);
				if (raw.length != 32) throw new IllegalStateException("암호화 키 v" + version + "는 32바이트여야 합니다");
				keys.put(version, new SecretKeySpec(raw, "AES"));
			});
		}
		this.currentVersion = c.currentVersion();
	}

	public record Sealed(String ciphertext, int keyVersion) {
	}

	public Sealed encrypt(String plain) {
		SecretKey key = key(currentVersion);
		try {
			byte[] iv = new byte[IV_BYTES];
			random.nextBytes(iv);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
			byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
			byte[] out = ByteBuffer.allocate(iv.length + ct.length).put(iv).put(ct).array();
			return new Sealed(Base64.getEncoder().encodeToString(out), currentVersion);
		} catch (Exception e) {
			throw new IllegalStateException("암호화 실패");
		}
	}

	public String decrypt(String ciphertext, int keyVersion) {
		SecretKey key = key(keyVersion);
		try {
			byte[] in = Base64.getDecoder().decode(ciphertext);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, in, 0, IV_BYTES));
			return new String(cipher.doFinal(in, IV_BYTES, in.length - IV_BYTES), StandardCharsets.UTF_8);
		} catch (Exception e) {
			// 원인 예외에 값이 섞이지 않도록 메시지만 남긴다
			throw new IllegalStateException("복호화 실패 (키 버전 " + keyVersion + ")");
		}
	}

	public static String last4(String secret) {
		return secret == null || secret.length() < 4 ? "****" : secret.substring(secret.length() - 4);
	}

	private SecretKey key(int version) {
		SecretKey key = keys.get(version);
		if (key == null) throw new IllegalStateException("암호화 키 v" + version + "가 설정되지 않았습니다 (briefly.crypto.keys)");
		return key;
	}
}
