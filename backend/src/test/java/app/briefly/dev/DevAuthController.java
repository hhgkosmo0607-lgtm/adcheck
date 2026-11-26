package app.briefly.dev;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import app.briefly.platform.config.BrieflyProperties;
import app.briefly.support.TestTokens;

/** 로컬 개발 전용 가짜 로그인. dev 프로필에서만 켜진다 (테스트 소스에만 있어 배포본에는 아예 없다). */
@RestController
@Profile("dev")
class DevAuthController {

	private final BrieflyProperties props;

	DevAuthController(BrieflyProperties props) {
		this.props = props;
	}

	record Login(String email) {
	}

	record Token(String accessToken, UUID userId) {
	}

	@PostMapping("/api/public/dev/login")
	Token login(@RequestBody Login body) {
		String email = body.email() == null || body.email().isBlank() ? "dev@briefly.local" : body.email().strip();
		UUID id = UUID.nameUUIDFromBytes(email.getBytes(StandardCharsets.UTF_8));
		return new Token(TestTokens.issue(props.auth().jwtSecret(), id, email), id);
	}
}
