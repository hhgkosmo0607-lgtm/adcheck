package app.briefly.ad.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import app.briefly.ad.application.port.AdRequestStore;
import app.briefly.ad.domain.AdRequest;
import app.briefly.ad.domain.BriefDraft;
import app.briefly.platform.common.Json;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.domain.UserId;

@Repository
public class RequestRepository implements AdRequestStore {

	private final UserScopedJdbc db;
	private final Json json;

	public RequestRepository(UserScopedJdbc db, Json json) {
		this.db = db;
		this.json = json;
	}

	public UUID insert(UserId user, String rawText, BriefDraft draft, AdRequest.Phase phase) {
		return db.sql(user, """
				insert into requests (user_id, brand_id, product_id, raw_text, brief, status)
				values (:userId, :brandId, :productId, :raw, cast(:brief as jsonb), :status) returning id
				""").param("brandId", draft.brandId()).param("productId", draft.productId()).param("raw", rawText).param("brief", json.write(draft))
				.param("status", phase.name()).query(UUID.class).single();
	}

	public void update(UserId user, UUID id, BriefDraft draft, AdRequest.Phase phase) {
		db.sql(user, """
				update requests set brand_id = :brandId, product_id = :productId, brief = cast(:brief as jsonb), status = :status, updated_at = now()
				where user_id = :userId and id = :id
				""").param("brandId", draft.brandId()).param("productId", draft.productId()).param("brief", json.write(draft)).param("status", phase.name())
				.param("id", id).update();
	}

	public Optional<AdRequest> find(UserId user, UUID id) {
		return db.sql(user, "select * from requests where user_id = :userId and id = :id").param("id", id)
				.query(this::map).optional();
	}

	public List<AdRequest> list(UserId user, int limit) {
		return db.sql(user, "select * from requests where user_id = :userId order by created_at desc limit :limit")
				.param("limit", limit).query(this::map).list();
	}

	private AdRequest map(ResultSet rs, int row) throws SQLException {
		return new AdRequest(rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class),
				rs.getObject("product_id", UUID.class),
				rs.getString("raw_text"), json.read(rs.getString("brief"), BriefDraft.class),
				AdRequest.Phase.valueOf(rs.getString("status")), rs.getObject("created_at", OffsetDateTime.class));
	}
}
