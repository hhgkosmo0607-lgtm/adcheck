package app.adcheck.platform.security;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import app.adcheck.platform.config.AdcheckProperties;

/**
 * 로그인 확인. 화면이 Supabase Auth로 받은 JWT를 요청마다 검증해 사용자 ID(sub)를 꺼낸다.
 * 로그인 없이 열리는 곳은 /api/public/** (서명된 이미지 주소, 콜백) 뿐이다.
 */
@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http.csrf(c -> c.disable())
				.cors(Customizer.withDefaults())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.authorizeHttpRequests(a -> a
						.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
						.requestMatchers("/api/public/**", "/v3/api-docs/**", "/error").permitAll()
						.anyRequest().authenticated())
				.oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
		http.addFilterAfter(new AiCallerFilter(), AuthorizationFilter.class);
		return http.build();
	}

	@Bean
	JwtDecoder jwtDecoder(AdcheckProperties props) {
		var auth = props.auth();
		NimbusJwtDecoder decoder;
		if (auth.jwtSecret() != null && !auth.jwtSecret().isBlank()) {
			var key = new SecretKeySpec(auth.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
			decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
		} else if (auth.supabaseUrl() != null && !auth.supabaseUrl().isBlank()) {
			decoder = NimbusJwtDecoder.withJwkSetUri(auth.supabaseUrl() + "/auth/v1/.well-known/jwks.json")
					.jwsAlgorithms(algs -> {
						algs.add(SignatureAlgorithm.ES256);
						algs.add(SignatureAlgorithm.RS256);
					})
					.build();
		} else {
			throw new IllegalStateException(
					"로그인 토큰 검증 설정이 없습니다. adcheck.auth.supabase-url 또는 adcheck.auth.jwt-secret 을 넣어주세요");
		}
		OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>("aud",
				aud -> aud != null && aud.contains(auth.audience()));
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(), audience));
		return decoder;
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(AdcheckProperties props,
			@org.springframework.beans.factory.annotation.Value("${adcheck.cors-extra-origins:}") String extraOrigins) {
		var cors = new CorsConfiguration();
		// 폰 등 다른 기기에서 개발 서버를 볼 때: 쉼표로 구분한 주소를 더 허용한다 (예: http://192.168.0.29:3000). 운영에서는 비운다
		var origins = new ArrayList<String>(List.of(props.webOrigin()));
		for (String o : extraOrigins.split(",")) if (!o.isBlank()) origins.add(o.strip());
		cors.setAllowedOrigins(origins);
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		var source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", cors);
		return source;
	}
}
