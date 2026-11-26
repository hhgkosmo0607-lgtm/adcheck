package app.briefly.catalog.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import app.briefly.catalog.domain.ProductPhotos;
import app.briefly.shared.domain.error.NotFoundException;
import tools.jackson.core.type.TypeReference;

import app.briefly.catalog.application.port.BrandStore;
import app.briefly.catalog.domain.Asset;
import app.briefly.catalog.domain.Brand;
import app.briefly.platform.common.Json;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.domain.PhotoFocus;
import app.briefly.shared.domain.UserId;

@Repository
public class BrandRepository implements BrandStore {

	private final UserScopedJdbc db;
	private final Json json;

	public BrandRepository(UserScopedJdbc db, Json json) {
		this.db = db;
		this.json = json;
	}

	/** 최근 광고를 만든 브랜드가 앞에 온다. 한 번도 안 쓴 브랜드는 만든 순서로 뒤에 */
	public List<Brand> list(UserId user) {
		return db.sql(user, """
				select * from brands where user_id = :userId
				order by last_used_at desc nulls last, created_at
				""").query(this::map).list();
	}

	public void touch(UserId user, UUID brandId) {
		db.sql(user, "update brands set last_used_at = now() where user_id = :userId and id = :id")
				.param("id", brandId).update();
	}

	public Optional<Brand> find(UserId user, UUID id) {
		return db.sql(user, "select * from brands where user_id = :userId and id = :id")
				.param("id", id).query(this::map).optional();
	}

	public UUID insert(UserId user, Brand b) {
		return db.sql(user, """
				insert into brands (user_id, name, target, tone, category, forbidden_terms, design, required_notices)
				values (:userId, :name, :target, cast(:tone as jsonb), :category, cast(:forbidden as jsonb), cast(:design as jsonb),
				    coalesce(cast(:notices as jsonb), '[]'::jsonb))
				returning id
				""")
				.params(params(b))
				.query(UUID.class).single();
	}

	public boolean update(UserId user, UUID id, Brand b) {
		return db.sql(user, """
				update brands set name = :name, target = :target, tone = cast(:tone as jsonb), category = :category,
				    forbidden_terms = cast(:forbidden as jsonb), design = cast(:design as jsonb),
				    required_notices = coalesce(cast(:notices as jsonb), required_notices), updated_at = now()
				where user_id = :userId and id = :id
				""")
				.params(params(b)).param("id", id)
				.update() == 1;
	}

	/** 로고만 바꾼다 (디자인의 나머지 값은 그대로). */
	public void setLogo(UserId user, UUID brandId, UUID logoAssetId) {
		db.sql(user, """
				update brands set design = jsonb_set(design, '{logoAssetId}', coalesce(to_jsonb(cast(:logo as text)), 'null'::jsonb)),
				    updated_at = now()
				where user_id = :userId and id = :id
				""").param("logo", logoAssetId == null ? null : logoAssetId.toString()).param("id", brandId).update();
	}

	private Map<String, Object> params(Brand b) {
		var p = new HashMap<String, Object>();
		p.put("name", b.name());
		p.put("target", b.target());
		p.put("tone", json.write(b.tone() == null ? new Brand.Tone(true, false, null) : b.tone()));
		p.put("category", (b.category() == null ? Brand.Category.GENERAL : b.category()).name());
		p.put("forbidden", json.write(b.forbiddenTerms() == null ? List.of() : b.forbiddenTerms()));
		p.put("design", json.write(b.design() == null ? new Brand.Design(null, null, null) : b.design()));
		// 필수 고지를 보내지 않은 수정은 저장된 값을 그대로 둔다
		p.put("notices", b.requiredNotices() == null ? null : json.write(b.requiredNotices()));
		return p;
	}

	private Brand map(ResultSet rs, int row) throws SQLException {
		return new Brand(
				rs.getObject("id", UUID.class),
				rs.getString("name"),
				rs.getString("target"),
				json.read(rs.getString("tone"), Brand.Tone.class),
				Brand.Category.valueOf(rs.getString("category")),
				json.read(rs.getString("forbidden_terms"), new TypeReference<List<String>>() {
				}),
				json.read(rs.getString("design"), Brand.Design.class),
				json.read(rs.getString("required_notices"), new TypeReference<List<String>>() {
				}));
	}

	// ---- 파일 (로고는 브랜드, 사진은 제품) ----

	public Optional<Asset> asset(UserId user, UUID assetId) {
		return db.sql(user, "select * from assets where user_id = :userId and id = :id")
				.param("id", assetId).query(this::mapAsset).optional();
	}

	public List<Asset> productPhotos(UserId user, UUID productId) {
		return db.sql(user, """
				select * from assets where user_id = :userId and product_id = :productId order by sort_order, created_at
				""").param("productId", productId).query(this::mapAsset).list();
	}

	/** 새 사진은 그 제품 사진의 맨 뒤에 붙는다 (맨 앞이 대표라 올린다고 표지가 바뀌지 않게) */
	public UUID addAsset(UserId user, UUID brandId, UUID productId, Asset.Kind kind, String path, String contentType,
			String name, PhotoFocus focus) {
		return db.sql(user, """
				insert into assets (user_id, brand_id, product_id, kind, storage_path, content_type, original_name, focus, sort_order)
				values (:userId, :brandId, :productId, :kind, :path, :contentType, :name, cast(:focus as jsonb),
				    (select coalesce(max(sort_order) + 1, 0) from assets where user_id = :userId and product_id = :productId))
				returning id
				""").param("brandId", brandId).param("productId", productId).param("kind", kind.name())
				.param("path", path).param("contentType", contentType).param("name", name).param("focus", focus == null ? null : json.write(focus))
				.query(UUID.class).single();
	}

	@Transactional
	public UUID addProductPhoto(UserId user, UUID brandId, UUID productId, Asset.Kind kind, String path, String contentType, String name) {
		// 동시에 도착한 사진도 같은 제품 줄을 잠가 장수와 순서를 정한다.
		db.sql(user, "select id from products where user_id = :userId and id = :id and hidden_at is null for update")
				.param("id", productId).query(UUID.class).optional().orElseThrow(() -> new NotFoundException("제품"));
		var existing = productPhotos(user, productId);
		ProductPhotos.requireRoom(existing.size(), 1);
		UUID id = addAsset(user, brandId, productId, kind == null ? ProductPhotos.defaultKind(existing) : kind, path, contentType, name, null);
		db.sql(user, "update assets set analysis_status = :state where user_id = :userId and id = :id")
				.param("state", (kind == null ? Asset.AnalysisStatus.PENDING : Asset.AnalysisStatus.USER).name()).param("id", id).update();
		return id;
	}

	public boolean setAssetKind(UserId user, UUID assetId, Asset.Kind kind) {
		var current = asset(user, assetId);
		if (current.isEmpty()) return false;
		var changed = current.get().withUserKind(kind);
		return db.sql(user, "update assets set kind = :kind, analysis_status = :state where user_id = :userId and id = :id")
				.param("kind", changed.kind().name()).param("state", changed.analysisStatus().name()).param("id", assetId).update() == 1;
	}

	public void setAssetFocus(UserId user, UUID assetId, PhotoFocus focus) {
		db.sql(user, "update assets set focus = cast(:focus as jsonb) where user_id = :userId and id = :id and focus is null")
				.param("focus", json.write(focus)).param("id", assetId).update();
	}

	/** 제품 사진 순서를 통째로 바꾼다. photoIds는 그 제품의 사진 전부 (검사는 ProductPhotos.requireSameSet) */
	public void reorderPhotos(UserId user, UUID productId, List<UUID> photoIds) {
		for (int i = 0; i < photoIds.size(); i++) {
			db.sql(user, "update assets set sort_order = :n where user_id = :userId and product_id = :productId and id = :id")
					.param("n", i).param("productId", productId).param("id", photoIds.get(i)).update();
		}
	}

	public boolean deleteAsset(UserId user, UUID assetId) {
		return db.sql(user, "delete from assets where user_id = :userId and id = :id").param("id", assetId).update() == 1;
	}

	private Asset mapAsset(ResultSet rs, int row) throws SQLException {
		return new Asset(rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class),
				rs.getObject("product_id", UUID.class), Asset.Kind.valueOf(rs.getString("kind")),
				rs.getString("storage_path"), rs.getString("content_type"), rs.getString("original_name"), json.read(rs.getString("focus"), PhotoFocus.class), Asset.AnalysisStatus.valueOf(rs.getString("analysis_status")));
	}
}
