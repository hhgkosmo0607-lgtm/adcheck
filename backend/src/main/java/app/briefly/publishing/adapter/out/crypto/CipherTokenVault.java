package app.briefly.publishing.adapter.out.crypto;

import org.springframework.stereotype.Component;

import app.briefly.platform.crypto.TokenCipher;
import app.briefly.publishing.application.port.TokenVault;

@Component
public class CipherTokenVault implements TokenVault {
	private final TokenCipher cipher;
	public CipherTokenVault(TokenCipher cipher) {
		this.cipher = cipher;
	}

	public Sealed encrypt(String plain) {
		var value = cipher.encrypt(plain);
		return new Sealed(value.ciphertext(), value.keyVersion());
	}

	public String decrypt(String ciphertext, int keyVersion) {
		return cipher.decrypt(ciphertext, keyVersion);
	}
}
