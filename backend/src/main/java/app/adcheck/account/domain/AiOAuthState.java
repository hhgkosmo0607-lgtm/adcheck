package app.adcheck.account.domain;

import app.adcheck.shared.domain.UserId;

public record AiOAuthState(UserId user, String verifier, AiReturnTo returnTo) {
    @Override public String toString() { return "AiOAuthState[비공개]"; }
}
