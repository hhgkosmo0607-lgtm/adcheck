package app.briefly.platform.security;

import java.util.Set;
import java.util.UUID;

import app.briefly.shared.domain.UserId;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.MethodParameter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 컨트롤러의 UserId 파라미터를 로그인 토큰의 sub로 채운다.
 * 처음 보는 사용자는 users 테이블에 만든다.
 */
@Component
public class CurrentUserResolver implements HandlerMethodArgumentResolver {

	private final JdbcClient jdbc;
	private final Set<UUID> known = ConcurrentHashMap.newKeySet();

	public CurrentUserResolver(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return parameter.getParameterType() == UserId.class;
	}

	@Override
	public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav, NativeWebRequest request,
			WebDataBinderFactory binderFactory) {
		if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token)) {
			throw new IllegalStateException("로그인 토큰이 없습니다");
		}
		UUID id = UUID.fromString(token.getToken().getSubject());
		// 저장에 성공한 뒤에만 기억한다. 실패하면 다음 요청에서 다시 만든다.
		if (!known.contains(id)) {
			String email = token.getToken().getClaimAsString("email");
			jdbc.sql("""
					insert into users (id, email) values (:id, :email)
					on conflict (id) do update set email = excluded.email
					""").param("id", id).param("email", email == null ? "" : email).update();
			known.add(id);
		}
		return new UserId(id);
	}

	/** 계정을 지웠을 때: 다음 요청에서 사용자 줄을 다시 만들게 기억을 지운다 */
	public void forget(UUID id) {
		known.remove(id);
	}
}
