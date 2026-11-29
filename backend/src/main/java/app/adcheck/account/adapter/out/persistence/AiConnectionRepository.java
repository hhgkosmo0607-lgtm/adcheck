package app.adcheck.account.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import app.adcheck.account.application.port.AiConnectionStore;
import app.adcheck.account.domain.AiConnection;
import app.adcheck.platform.ai.UserAiKeys;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.platform.crypto.TokenCipher;
import app.adcheck.shared.domain.UserId;

/** 암호화된 사용자 키 저장. 조회는 끝 네 자리만 내보낸다. */
@Repository
public class AiConnectionRepository implements AiConnectionStore, UserAiKeys {
    private final UserScopedJdbc db;
    private final TokenCipher cipher;

    public AiConnectionRepository(UserScopedJdbc db, TokenCipher cipher) { this.db = db; this.cipher = cipher; }

    @Override public List<AiConnection> list(UserId user) {
        return db.sql(user, "select provider, status, key_last4, connected_at, last_used_at from ai_connections where user_id = :userId and provider = 'OPENROUTER'")
                .query((rs, i) -> new AiConnection(rs.getString("provider"), rs.getString("status"), rs.getString("key_last4"),
                        rs.getObject("connected_at", OffsetDateTime.class), rs.getObject("last_used_at", OffsetDateTime.class))).list();
    }

    @Override public void save(UserId user, String key) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("연결 키가 없습니다");
        var sealed = cipher.encrypt(key);
        db.sql(user, """
                insert into ai_connections (user_id, provider, key_encrypted, key_last4, key_version, status)
                values (:userId, 'OPENROUTER', :encrypted, :last4, :version, 'CONNECTED')
                on conflict (user_id, provider) do update set key_encrypted = excluded.key_encrypted,
                    key_last4 = excluded.key_last4, key_version = excluded.key_version, status = 'CONNECTED',
                    connected_at = now(), last_used_at = null
                """).param("encrypted", sealed.ciphertext()).param("last4", TokenCipher.last4(key))
                .param("version", sealed.keyVersion()).update();
    }

    @Override @Transactional public void delete(UserId user) {
        db.sql(user, "delete from ai_connections where user_id = :userId and provider = 'OPENROUTER'").update();
        db.sql(user, "delete from oauth_states where user_id = :userId and provider = 'OPENROUTER'").update();
    }

    @Override public Optional<Key> openRouter(UserId user) {
        return db.sql(user, """
                select key_encrypted, key_version from ai_connections
                where user_id = :userId and provider = 'OPENROUTER' and status = 'CONNECTED' and key_encrypted is not null
                """).query((rs, i) -> new Key(cipher.decrypt(rs.getString("key_encrypted"), rs.getInt("key_version")),
                        rs.getString("key_encrypted"))).optional();
    }

    @Override public void needsAttention(UserId user, Key key) {
        db.sql(user, """
                update ai_connections set status = 'NEEDS_ATTENTION'
                where user_id = :userId and provider = 'OPENROUTER' and key_encrypted = :revision
                """).param("revision", key.revision()).update();
    }

    @Override public void used(UserId user, Key key) {
        db.sql(user, """
                update ai_connections set last_used_at = now()
                where user_id = :userId and provider = 'OPENROUTER' and key_encrypted = :revision
                """).param("revision", key.revision()).update();
    }
}
