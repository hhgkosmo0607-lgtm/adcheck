package app.adcheck.account.application.port;

import app.adcheck.account.domain.Pkce;

public interface OpenRouterOAuth {
    String authorizeUrl(Pkce pkce);
    String exchange(String code, String verifier);
}
