package app.briefly.account.application;

import java.util.List;
import app.briefly.account.application.port.AiConnectionStore;
import app.briefly.account.application.port.AiOAuthStates;
import app.briefly.account.application.port.OpenRouterOAuth;
import app.briefly.account.domain.AiConnection;
import app.briefly.account.domain.AiReturnTo;
import app.briefly.account.domain.Pkce;
import app.briefly.shared.domain.UserId;

/** 연결 시작·완료·해제 흐름. 교환 실패 내용에는 외부 응답을 넣지 않는다. */
public class AiConnections {
    private final AiConnectionStore connections;
    private final AiOAuthStates states;
    private final OpenRouterOAuth oauth;

    public AiConnections(AiConnectionStore connections, AiOAuthStates states, OpenRouterOAuth oauth) {
        this.connections = connections;
        this.states = states;
        this.oauth = oauth;
    }

    public String start(UserId user, AiReturnTo returnTo) {
        var pkce = Pkce.create();
        states.create(user, pkce, returnTo);
        return oauth.authorizeUrl(pkce);
    }

    public record Result(AiReturnTo returnTo, String result, String message) { }

    public Result finish(String code, String state, String error, UserId caller) {
        if (state == null || state.isBlank()) return new Result(AiReturnTo.WEB, "cancelled", "연결을 취소했어요.");
        var stored = states.consume(state, caller);
        if (stored.isEmpty()) return new Result(AiReturnTo.WEB, "error", "연결 요청이 만료되었거나 올바르지 않아요. 다시 연결해 주세요.");
        var pending = stored.get();
        if (error != null || code == null || code.isBlank())
            return new Result(pending.returnTo(), "cancelled", "연결을 취소했어요.");
        try {
            connections.save(pending.user(), oauth.exchange(code, pending.verifier()));
            return new Result(pending.returnTo(), "ok", "OpenRouter 계정을 연결했어요.");
        } catch (RuntimeException e) {
            return new Result(pending.returnTo(), "error", "OpenRouter 연결에 실패했어요. 잠시 뒤 다시 연결해 주세요.");
        }
    }

    public List<AiConnection> list(UserId user) { return connections.list(user); }
    public void disconnect(UserId user) { connections.delete(user); }
}
