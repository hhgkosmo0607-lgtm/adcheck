package app.adcheck.account.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/** 일회용 연결 확인값과 PKCE. 검증값은 외부 주소·로그에 넣지 않는다. */
public record Pkce(String state, String verifier) {
    public static Pkce create() { return new Pkce(random(), random()); }

    private static String random() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String challenge() {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("연결 확인값을 만들지 못했습니다");
        }
    }

    @Override public String toString() { return "Pkce[비공개]"; }
}
