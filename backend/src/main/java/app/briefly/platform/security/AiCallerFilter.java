package app.briefly.platform.security;

import java.io.IOException;
import java.util.UUID;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiCaller;

/** 인증·인가가 끝난 요청에만 AI 호출자를 넣는다. 요청이 끝나면 문맥이 남지 않는다. */
public class AiCallerFilter extends OncePerRequestFilter {
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
            chain.doFilter(request, response);
            return;
        }
        var user = new UserId(UUID.fromString(token.getToken().getSubject()));
        try {
            ScopedValue.where(AiCaller.USER, user).call(() -> { chain.doFilter(request, response); return null; });
        } catch (IOException | ServletException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServletException("요청 처리에 실패했습니다");
        }
    }
}
