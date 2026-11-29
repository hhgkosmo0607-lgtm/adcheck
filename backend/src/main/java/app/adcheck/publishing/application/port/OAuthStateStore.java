package app.adcheck.publishing.application.port;

import java.util.Optional;
import java.util.UUID;

import app.adcheck.publishing.domain.OAuthState;
import app.adcheck.publishing.domain.ReturnTo;
import app.adcheck.shared.domain.UserId;

public interface OAuthStateStore {
	String create(UserId user, UUID brandId, String provider, ReturnTo returnTo);
	Optional<OAuthState> consume(String state, String provider);
	ReturnTo returnTo(String state, String provider);
}
