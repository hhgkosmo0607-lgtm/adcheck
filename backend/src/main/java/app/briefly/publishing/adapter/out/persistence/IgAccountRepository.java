package app.briefly.publishing.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;

import app.briefly.platform.common.Json;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.publishing.application.port.IgAccountStore;
import app.briefly.publishing.domain.IgAccount;
import app.briefly.shared.domain.UserId;

@Repository
public class IgAccountRepository implements IgAccountStore {

	private final UserScopedJdbc db;
	private final Json json;

	public IgAccountRepository(UserScopedJdbc db, Json json) {
		this.db = db;
		this.json = json;
	}

	public Optional<IgAccount> forBrand(UserId user, UUID brandId) {
		return db.sql(user, "select * from ig_accounts where user_id = :userId and brand_id = :brandId")
				.param("brandId", brandId).query(this::map).optional();
	}

	/** 브랜드 하나에 계정 하나: 다시 연결하면 덮어쓴다. */
	public UUID upsert(UserId user, UUID brandId, String igUserId, String username, String picture, String accountType,
			String tokenEncrypted, int keyVersion, String last4, List<String> scopes, OffsetDateTime expiresAt) {
		return db.sql(user, """
				insert into ig_accounts (user_id, brand_id, ig_user_id, username, profile_picture_url, account_type,
				    token_encrypted, key_version, token_last4, scopes, expires_at, status, connected_at)
				values (:userId, :brandId, :igUserId, :username, :picture, :type, :token, :keyVersion, :last4,
				    cast(:scopes as jsonb), :expiresAt, 'CONNECTED', now())
				on conflict (brand_id) do update set
				    ig_user_id = excluded.ig_user_id, username = excluded.username,
				    profile_picture_url = excluded.profile_picture_url, account_type = excluded.account_type,
				    token_encrypted = excluded.token_encrypted, key_version = excluded.key_version,
				    token_last4 = excluded.token_last4, scopes = excluded.scopes, expires_at = excluded.expires_at,
				    status = 'CONNECTED', connected_at = now()
				where ig_accounts.user_id = :userId
				returning id
				""").param("brandId", brandId).param("igUserId", igUserId).param("username", username)
				.param("picture", picture).param("type", accountType).param("token", tokenEncrypted)
				.param("keyVersion", keyVersion).param("last4", last4).param("scopes", json.write(scopes))
				.param("expiresAt", expiresAt).query(UUID.class).single();
	}

	public void setNature(UserId user, UUID id, IgAccount.Nature nature) {
		db.sql(user, "update ig_accounts set account_nature = :nature where user_id = :userId and id = :id")
				.param("nature", nature.name()).param("id", id).update();
	}

	public void setAutoPublish(UserId user, UUID id, boolean enabled) {
		db.sql(user, "update ig_accounts set auto_publish = :enabled where user_id = :userId and id = :id")
				.param("enabled", enabled).param("id", id).update();
	}

	public void setStatus(UserId user, UUID id, IgAccount.Status status) {
		db.sql(user, "update ig_accounts set status = :status where user_id = :userId and id = :id")
				.param("status", status.name()).param("id", id).update();
	}

	public void markUsed(UserId user, UUID id) {
		db.sql(user, "update ig_accounts set last_used_at = now() where user_id = :userId and id = :id")
				.param("id", id).update();
	}

	/** 해제: 토큰을 즉시 지운다. */
	public boolean disconnect(UserId user, UUID brandId) {
		return db.sql(user, """
				update ig_accounts set token_encrypted = null, token_last4 = null, status = 'DISCONNECTED'
				where user_id = :userId and brand_id = :brandId
				""").param("brandId", brandId).update() == 1;
	}

	public void event(UserId user, UUID connectionId, String event, String detail) {
		db.sql(user, """
				insert into connection_events (user_id, provider, connection_id, event, detail)
				values (:userId, 'INSTAGRAM', :connectionId, :event, :detail)
				""").param("connectionId", connectionId).param("event", event).param("detail", detail).update();
	}

	private IgAccount map(ResultSet rs, int row) throws SQLException {
		return new IgAccount(rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class),
				rs.getString("ig_user_id"), rs.getString("username"), rs.getString("profile_picture_url"),
				rs.getString("account_type"), IgAccount.Nature.valueOf(rs.getString("account_nature")),
				rs.getString("token_encrypted"), rs.getObject("key_version", Integer.class), rs.getString("token_last4"),
				json.read(rs.getString("scopes"), new TypeReference<List<String>>() {
				}), rs.getObject("expires_at", OffsetDateTime.class), IgAccount.Status.valueOf(rs.getString("status")),
				rs.getBoolean("auto_publish"));
	}
}
