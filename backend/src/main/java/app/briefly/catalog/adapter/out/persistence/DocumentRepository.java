package app.briefly.catalog.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import app.briefly.catalog.application.port.DocumentStore;
import app.briefly.catalog.domain.ProductDocument;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.domain.JobStatus;
import app.briefly.shared.domain.UserId;

/** DocumentStore 구현. product_documents 표를 사용자 조건과 함께 읽고 쓴다. 사실 수는 brand_facts에서 센다. */
@Repository
public class DocumentRepository implements DocumentStore {

	private static final String SELECT = """
			select d.*, (select count(*) from brand_facts f where f.user_id = :userId and f.document_id = d.id) as fact_count,
			  (select count(distinct f.product_id) from brand_facts f where f.user_id = :userId and f.document_id = d.id) as product_count
			from product_documents d where d.user_id = :userId
			""";

	private final UserScopedJdbc db;

	public DocumentRepository(UserScopedJdbc db) {
		this.db = db;
	}

	@Override
	public void insert(UserId user, ProductDocument d) {
		db.sql(user, """
				insert into product_documents (id, user_id, brand_id, product_id, name, storage_path, content_type, status)
				values (:id, :userId, :brand, :product, :name, :path, :contentType, :status)
				""").param("id", d.id()).param("brand", d.brandId()).param("product", d.productId(), Types.OTHER).param("name", d.name())
				.param("path", d.storagePath()).param("contentType", d.contentType(), Types.VARCHAR).param("status", d.status().name())
				.update();
	}

	@Override
	public Optional<ProductDocument> find(UserId user, UUID id) {
		return db.sql(user, SELECT + " and d.id = :id").param("id", id).query(DocumentRepository::map).optional();
	}

	@Override
	public List<ProductDocument> list(UserId user, UUID productId) {
		return db.sql(user, SELECT + " and d.product_id = :product order by d.created_at desc, d.id")
				.param("product", productId).query(DocumentRepository::map).list();
	}

	@Override
	public List<ProductDocument> listForBrand(UserId user, UUID brandId) {
		return db.sql(user, SELECT + " and d.brand_id = :brand and d.product_id is null order by d.created_at desc, d.id")
				.param("brand", brandId).query(DocumentRepository::map).list();
	}

	@Override
	public void save(UserId user, ProductDocument d) {
		db.sql(user, """
				update product_documents set status = :status, stage = :stage, unread_pages = :unread, error = :error, updated_at = now()
				where user_id = :userId and id = :id
				""").param("id", d.id()).param("status", d.status().name())
				.param("stage", d.stage() == null ? null : d.stage().name(), Types.VARCHAR).param("unread", d.unreadPages())
				.param("error", d.error(), Types.VARCHAR).update();
	}

	/** brand_facts.document_id가 on delete cascade라 그 문서에서 온 사실도 함께 지워진다 */
	@Override
	public boolean delete(UserId user, UUID id) {
		return db.sql(user, "delete from product_documents where user_id = :userId and id = :id").param("id", id).update() > 0;
	}

	private static ProductDocument map(ResultSet rs, int row) throws SQLException {
		String stage = rs.getString("stage");
		return new ProductDocument(rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class),
				rs.getObject("product_id", UUID.class), rs.getString("name"), rs.getString("storage_path"), rs.getString("content_type"),
				JobStatus.valueOf(rs.getString("status")), stage == null ? null : ProductDocument.Stage.valueOf(stage),
				rs.getInt("fact_count"), rs.getInt("product_count"), rs.getInt("unread_pages"), rs.getString("error"), rs.getTimestamp("created_at").toInstant());
	}
}
