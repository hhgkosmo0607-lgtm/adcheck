package app.adcheck.publishing.domain;

import java.util.UUID;

import app.adcheck.shared.domain.UserId;

public record OAuthState(UserId user, UUID brandId, ReturnTo returnTo) {}
