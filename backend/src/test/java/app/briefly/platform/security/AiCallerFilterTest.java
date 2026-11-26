package app.briefly.platform.security;

import static org.assertj.core.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import app.briefly.shared.domain.ai.AiCaller;

class AiCallerFilterTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void bindsAuthenticatedCallerAndRestoresAfterFailure() {
        UUID id = UUID.randomUUID();
        var jwt = Jwt.withTokenValue("fake-token").header("alg", "none").subject(id.toString()).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        assertThatThrownBy(() -> new AiCallerFilter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), (req, res) -> {
            assertThat(AiCaller.USER.get().value()).isEqualTo(id);
            throw new IllegalStateException("시험 오류");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(AiCaller.USER.isBound()).isFalse();
    }

    @Test void anonymousCallbackHasNoCaller() throws Exception {
        new AiCallerFilter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (req, res) -> assertThat(AiCaller.USER.isBound()).isFalse());
    }
}
