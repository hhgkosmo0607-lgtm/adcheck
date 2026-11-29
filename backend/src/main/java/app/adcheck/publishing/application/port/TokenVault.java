package app.adcheck.publishing.application.port;

public interface TokenVault {
	record Sealed(String ciphertext, int keyVersion) {}
	Sealed encrypt(String plain);
	String decrypt(String ciphertext, int keyVersion);
	static String last4(String secret) {
		return secret == null || secret.length() < 4 ? "****" : secret.substring(secret.length() - 4);
	}
}
