package app.adcheck.publishing.application.port;

import java.util.UUID;

import app.adcheck.shared.domain.UserId;

public interface PostNotifier {
	void postDone(UserId user, UUID requestId);
	void postFailed(UserId user, UUID requestId);
}
