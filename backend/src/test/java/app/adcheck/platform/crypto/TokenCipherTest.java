package app.adcheck.platform.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

import app.adcheck.platform.config.AdcheckProperties;

class TokenCipherTest {

	static TokenCipher cipher(int current) {
		var crypto = new AdcheckProperties.Crypto(Map.of(
				1, "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
				2, "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXphYmNkZWY="), current, null);
		return new TokenCipher(new AdcheckProperties(null, null, null, crypto, null, null, null, null, null));
	}

	@Test
	void roundTripAndKeyRotation() {
		var v1 = cipher(1);
		var sealed = v1.encrypt("IGQVJ-secret-token-1234");
		assertThat(sealed.ciphertext()).doesNotContain("secret");
		assertThat(sealed.keyVersion()).isEqualTo(1);
		// 키를 v2로 바꾼 뒤에도 v1로 암호화한 값은 읽힌다
		var v2 = cipher(2);
		assertThat(v2.decrypt(sealed.ciphertext(), 1)).isEqualTo("IGQVJ-secret-token-1234");
		assertThat(v2.encrypt("x").keyVersion()).isEqualTo(2);
	}

	@Test
	void sameValueEncryptsDifferentlyAndTamperingFails() {
		var c = cipher(1);
		var a = c.encrypt("token");
		var b = c.encrypt("token");
		assertThat(a.ciphertext()).isNotEqualTo(b.ciphertext());
		String tampered = a.ciphertext().substring(0, 20) + (a.ciphertext().charAt(20) == 'A' ? 'B' : 'A')
				+ a.ciphertext().substring(21);
		assertThatThrownBy(() -> c.decrypt(tampered, 1)).hasMessageNotContaining("token");
	}

	@Test
	void last4() {
		assertThat(TokenCipher.last4("sk-or-v1-abcdef")).isEqualTo("cdef");
	}
}
