package app.briefly.publishing.application.port;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.briefly.publishing.domain.IgAccount;
import app.briefly.shared.domain.UserId;

public interface IgAccountStore {
	Optional<IgAccount> forBrand(UserId user, UUID brandId);
	UUID upsert(UserId user, UUID brandId, String igUserId, String username, String picture, String accountType,
			String tokenEncrypted, int keyVersion, String last4, List<String> scopes, OffsetDateTime expiresAt);
	void setNature(UserId user, UUID id, IgAccount.Nature nature);
	void setAutoPublish(UserId user, UUID id, boolean enabled);
	void setStatus(UserId user, UUID id, IgAccount.Status status);
	void markUsed(UserId user, UUID id);
	boolean disconnect(UserId user, UUID brandId);
	void event(UserId user, UUID connectionId, String event, String detail);
}
