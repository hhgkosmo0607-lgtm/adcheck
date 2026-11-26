package app.briefly.account.application.port;

import app.briefly.account.domain.Pkce;

public interface OpenRouterOAuth {
    String authorizeUrl(Pkce pkce);
    String exchange(String code, String verifier);
}
