package app.briefly.account.adapter.out.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import app.briefly.account.application.port.AiOAuthStates;
import app.briefly.account.domain.AiOAuthState;
import app.briefly.account.domain.AiReturnTo;
import app.briefly.account.domain.Pkce;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.domain.UserId;

/** 익명 콜백만 state로 찾는다. 제공자·10분 유효 기간을 검사하고 한 번에 지운다. */
@Repository
public class AiOAuthStateRepository implements AiOAuthStates {
    private final UserScopedJdbc db;
    private final JdbcClient callbacks;

    public AiOAuthStateRepository(UserScopedJdbc db, JdbcClient callbacks) {
        this.db = db;
        this.callbacks = callbacks;
    }

    @Override public void create(UserId user, Pkce pkce, AiReturnTo returnTo) {
        callbacks.sql("delete from oauth_states where provider = 'OPENROUTER' and created_at <= now() - interval '10 minutes'").update();
        db.sql(user, """
                insert into oauth_states (state, user_id, provider, return_to, code_verifier)
                values (:state, :userId, 'OPENROUTER', :returnTo, :verifier)
                """).param("state", pkce.state()).param("returnTo", returnTo.name()).param("verifier", pkce.verifier()).update();
    }

    @Override public Optional<AiOAuthState> consume(String state, UserId caller) {
        // 만료된 검증값도 지우되 사용하지 않는다. 남의 로그인으로 들어온 요청은 소비하지 않는다.
        return callbacks.sql("""
                delete from oauth_states where state = :state and provider = 'OPENROUTER'
                    and (cast(:caller as uuid) is null or user_id = cast(:caller as uuid))
                returning user_id, code_verifier, return_to, created_at > now() - interval '10 minutes' as valid
                """).param("state", state).param("caller", caller == null ? null : caller.value())
                .query((rs, i) -> rs.getBoolean("valid") && rs.getString("code_verifier") != null
                        ? new AiOAuthState(new UserId(rs.getObject("user_id", UUID.class)),
                                rs.getString("code_verifier"), AiReturnTo.valueOf(rs.getString("return_to"))) : null)
                .optional();
    }
}
