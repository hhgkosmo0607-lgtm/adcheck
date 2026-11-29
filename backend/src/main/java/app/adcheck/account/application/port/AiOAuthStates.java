package app.adcheck.account.application.port;

import java.util.Optional;
import app.adcheck.account.domain.AiOAuthState;
import app.adcheck.account.domain.AiReturnTo;
import app.adcheck.account.domain.Pkce;
import app.adcheck.shared.domain.UserId;

public interface AiOAuthStates {
    void create(UserId user, Pkce pkce, AiReturnTo returnTo);
    /** 로그인한 콜백이면 그 사용자와도 맞아야 한다. 익명 콜백은 일회용 state로 찾는다. */
    Optional<AiOAuthState> consume(String state, UserId caller);
}
