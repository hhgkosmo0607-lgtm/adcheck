package app.briefly.publishing.domain;

import java.util.UUID;

import app.briefly.shared.domain.UserId;

public record OAuthState(UserId user, UUID brandId, ReturnTo returnTo) {}
