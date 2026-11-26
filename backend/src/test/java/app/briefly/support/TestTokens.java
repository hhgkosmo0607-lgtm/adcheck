package app.briefly.support;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Supabase가 발급하는 것과 같은 모양의 로그인 토큰(HS256)을 만든다. */
public final class TestTokens {

	private TestTokens() {
	}

	public static String issue(String secret, UUID userId, String email) {
		var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
		var encoder = NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
		var now = Instant.now();
		var claims = JwtClaimsSet.builder()
				.subject(userId.toString())
				.audience(List.of("authenticated"))
				.claim("email", email)
				.claim("role", "authenticated")
				.issuedAt(now)
				.expiresAt(now.plusSeconds(3600 * 24))
				.build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
	}
}
