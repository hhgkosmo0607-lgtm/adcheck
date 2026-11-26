package app.briefly.account.domain;

import app.briefly.shared.domain.UserId;

public record AiOAuthState(UserId user, String verifier, AiReturnTo returnTo) {
    @Override public String toString() { return "AiOAuthState[비공개]"; }
}
