package app.briefly.publishing.adapter.out.persistence;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import app.briefly.publishing.application.port.OAuthStateStore;
import app.briefly.publishing.domain.OAuthState;
import app.briefly.publishing.domain.ReturnTo;
import app.briefly.shared.domain.UserId;

/**
	* 연결 과정의 일회용 확인값(state). 다른 사이트가 연결을 가로채는 공격을 막는다.
	* 콜백은 로그인 헤더 없이 들어오므로 state로 사용자를 찾고, 한 번 쓰면 지운다 (10분 유효).
	*/
@Repository
public class OAuthStateRepository implements OAuthStateStore {

	private final JdbcClient jdbc;
	private final SecureRandom random = new SecureRandom();

	public OAuthStateRepository(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public String create(UserId user, UUID brandId, String provider, ReturnTo returnTo) {
		byte[] b = new byte[32];
		random.nextBytes(b);
		String state = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
		jdbc.sql("insert into oauth_states (state, user_id, brand_id, provider, return_to) values (:s, :u, :b, :p, :r)")
				.param("s", state).param("u", user.value()).param("b", brandId).param("p", provider)
				.param("r", returnTo.name()).update();
		return state;
	}

	public Optional<OAuthState> consume(String state, String provider) {
		return jdbc.sql("""
				delete from oauth_states where state = :s and provider = :p and created_at > now() - interval '10 minutes'
				returning user_id, brand_id, return_to
				""").param("s", state).param("p", provider)
				.query((rs, i) -> new OAuthState(new UserId(rs.getObject(1, UUID.class)), rs.getObject(2, UUID.class),
						ReturnTo.valueOf(rs.getString(3))))
				.optional();
	}

	/** 돌아갈 곳만 본다 (지우지 않는다). 취소·실패로 돌아올 때도 시작한 곳(웹·앱)으로 보내려고. 모르는 state면 WEB */
	public ReturnTo returnTo(String state, String provider) {
		return jdbc.sql("select return_to from oauth_states where state = :s and provider = :p")
				.param("s", state).param("p", provider).query(String.class).optional()
				.map(ReturnTo::valueOf).orElse(ReturnTo.WEB);
	}
}
