package app.briefly.catalog.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.domain.BrandFact;
import app.briefly.catalog.domain.Product;
import app.briefly.platform.common.Json;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.domain.ProductSpecs;
import app.briefly.shared.domain.UserId;
import tools.jackson.core.type.TypeReference;

@Repository
public class ProductRepository implements ProductStore {

	private final UserScopedJdbc db;
	private final Json json;

	public ProductRepository(UserScopedJdbc db, Json json) {
		this.db = db;
		this.json = json;
	}

	public List<Product> list(UserId user, UUID brandId) {
		return db.sql(user, """
				select * from products where user_id = :userId and brand_id = :brandId and hidden_at is null
				order by updated_at desc
				""").param("brandId", brandId).query(this::map).list();
	}

	/** 제품 삭제: 목록에서 숨긴다. 이 제품으로 만든 지난 광고·게시 기록은 남는다. */
	public boolean hide(UserId user, UUID id) {
		return db.sql(user, "update products set hidden_at = now() where user_id = :userId and id = :id and hidden_at is null")
				.param("id", id).update() > 0;
	}

	public Optional<Product> find(UserId user, UUID id) {
		return db.sql(user, "select * from products where user_id = :userId and id = :id")
				.param("id", id).query(this::map).optional();
	}

	public UUID insert(UserId user, UUID brandId, String name, String price, String salesUrl) {
		return db.sql(user, """
				insert into products (user_id, brand_id, name, price, sales_url)
				values (:userId, :brandId, :name, :price, :salesUrl) returning id
				""").param("brandId", brandId).param("name", name).param("price", price).param("salesUrl", salesUrl)
				.query(UUID.class).single();
	}

	/** @param target null이면 그대로 두고, 빈 문자열이면 지운다 (브랜드 타깃으로) */
	public boolean update(UserId user, UUID id, String name, String price, String salesUrl, String target) {
		return db.sql(user, """
				update products set name = :name, price = :price, sales_url = :salesUrl,
				    target = case when cast(:target as text) is null then target else nullif(:target, '') end,
				    updated_at = now()
				where user_id = :userId and id = :id
				""").param("name", name).param("price", price).param("salesUrl", salesUrl).param("target", target)
				.param("id", id).update() == 1;
	}

	/** 광고에서 고른 장르를 제품에 기억한다 (다음 광고의 기본값). */
	public void setGenre(UserId user, UUID id, String genre) {
		db.sql(user, "update products set genre = :genre where user_id = :userId and id = :id")
				.param("genre", genre).param("id", id).update();
	}

	/** 광고 제작에서 고친 타깃을 제품에 기억해 다음 광고에도 쓴다. */
	public void setTarget(UserId user, UUID id, String target) {
		db.sql(user, "update products set target = :target where user_id = :userId and id = :id")
				.param("target", target).param("id", id).update();
	}

	/** 최근에 광고를 만든 제품이 목록 앞에 오게 한다. */
	public void touch(UserId user, UUID id) {
		db.sql(user, "update products set updated_at = now() where user_id = :userId and id = :id").param("id", id).update();
	}

	/** 상세 정보는 줄 목록 전체를 바꾼다 (빈 목록이면 지운다). */
	public boolean setSpecs(UserId user, UUID id, ProductSpecs specs) {
		return db.sql(user, "update products set specs = cast(:specs as jsonb), updated_at = now() where user_id = :userId and id = :id")
				.param("specs", json.write(specs.lines())).param("id", id).update() == 1;
	}

	private Product map(ResultSet rs, int row) throws SQLException {
		String specs = rs.getString("specs");
		return new Product(rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class), rs.getString("name"),
				rs.getString("price"), rs.getString("sales_url"), rs.getString("target"), rs.getString("genre"),
				specs == null ? null : new ProductSpecs(json.read(specs, new TypeReference<List<ProductSpecs.SpecLine>>() {
				})));
	}

	// ---- 사실 목록 (장점과 근거) ----

	public List<BrandFact> facts(UserId user, UUID productId) {
		return db.sql(user, "select * from brand_facts where user_id = :userId and product_id = :productId order by code")
				.param("productId", productId).query(ProductRepository::mapFact).list();
	}

	private static BrandFact mapFact(ResultSet rs, int row) throws SQLException {
		var source = new BrandFact.Source(BrandFact.SourceKind.valueOf(rs.getString("source_kind")), rs.getString("source_name"),
				rs.getString("source_locator"), rs.getString("quote"));
		return new BrandFact(rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("content"), rs.getString("evidence"),
				BrandFact.Status.valueOf(rs.getString("status")), source, rs.getObject("replaced_by", UUID.class));
	}

	/** 번호는 서버가 제품 안에서 매긴다 (fact_01, fact_02 ...). 지운 번호는 다시 쓰지 않는다. 상태와 상관없이 한 줄로 센다 */
	public BrandFact addFact(UserId user, Product product, BrandFact draft, UUID documentId) {
		int next = db.sql(user, """
				select coalesce(max(cast(substring(code from 6) as integer)), 0) + 1
				from brand_facts where user_id = :userId and product_id = :productId
				""").param("productId", product.id()).query(Integer.class).single();
		String code = "fact_%02d".formatted(next);
		var source = draft.source();
		UUID id = db.sql(user, """
				insert into brand_facts (user_id, brand_id, product_id, code, content, evidence, status, source_kind,
				    source_name, source_locator, quote, document_id)
				values (:userId, :brandId, :productId, :code, :content, :evidence, :status, :sourceKind,
				    :sourceName, :sourceLocator, :quote, :documentId) returning id
				""").param("brandId", product.brandId()).param("productId", product.id()).param("code", code)
				.param("content", draft.content()).param("evidence", draft.evidence(), Types.VARCHAR)
				.param("status", draft.status().name()).param("sourceKind", source.kind().name())
				.param("sourceName", source.name(), Types.VARCHAR).param("sourceLocator", source.locator(), Types.VARCHAR)
				.param("quote", source.quote(), Types.VARCHAR).param("documentId", documentId, Types.OTHER)
				.query(UUID.class).single();
		return draft.saved(id, code);
	}

	public Optional<UUID> factProduct(UserId user, UUID factId) {
		return db.sql(user, "select product_id from brand_facts where user_id = :userId and id = :id")
				.param("id", factId).query(UUID.class).optional();
	}

	public void saveFactState(UserId user, BrandFact fact) {
		db.sql(user, "update brand_facts set status = :status, replaced_by = :replacedBy where user_id = :userId and id = :id")
				.param("id", fact.id()).param("status", fact.status().name()).param("replacedBy", fact.replacedBy(), Types.OTHER)
				.update();
	}

	public boolean updateFact(UserId user, UUID productId, UUID factId, String content, String evidence) {
		return db.sql(user, """
				update brand_facts set content = :content, evidence = :evidence
				where user_id = :userId and product_id = :productId and id = :id
				""").param("productId", productId).param("id", factId).param("content", content)
				.param("evidence", evidence).update() == 1;
	}

	public boolean setFactEvidence(UserId user, UUID productId, String code, String evidence) {
		return db.sql(user, """
				update brand_facts set evidence = :evidence
				where user_id = :userId and product_id = :productId and code = :code
				""").param("productId", productId).param("code", code).param("evidence", evidence).update() == 1;
	}

	public boolean deleteFact(UserId user, UUID productId, UUID factId) {
		return db.sql(user, "delete from brand_facts where user_id = :userId and product_id = :productId and id = :id")
				.param("productId", productId).param("id", factId).update() == 1;
	}
}
