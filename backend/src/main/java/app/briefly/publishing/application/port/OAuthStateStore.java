package app.briefly.publishing.application.port;

import java.util.Optional;
import java.util.UUID;

import app.briefly.publishing.domain.OAuthState;
import app.briefly.publishing.domain.ReturnTo;
import app.briefly.shared.domain.UserId;

public interface OAuthStateStore {
	String create(UserId user, UUID brandId, String provider, ReturnTo returnTo);
	Optional<OAuthState> consume(String state, String provider);
	ReturnTo returnTo(String state, String provider);
}
