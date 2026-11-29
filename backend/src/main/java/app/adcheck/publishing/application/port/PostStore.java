package app.adcheck.publishing.application.port;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.publishing.domain.Post;
import app.adcheck.shared.domain.UserId;

public interface PostStore {
	UUID create(UserId user, UUID contentId, UUID igAccountId);
	void published(UserId user, UUID id, String mediaId, String permalink);
	void failed(UserId user, UUID id, String error);
	void deferred(UserId user, UUID id, String reason, OffsetDateTime retryAt);
	Optional<Post> find(UserId user, UUID id);
	boolean anyPublished(UserId user, UUID requestId);
	List<Post> forContent(UserId user, UUID contentId);
}
