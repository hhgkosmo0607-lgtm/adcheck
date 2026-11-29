package app.adcheck.page.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;

import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.domain.Dropped;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.PageReport;
import app.adcheck.page.domain.PageStage;
import app.adcheck.platform.common.Json;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;

/** PageStore 구현. pages 표를 사용자 조건과 함께 읽고 쓴다. 초안·검수 결과·뺀 글·이미지 경로는 jsonb다. */
@Repository
public class PageRepository implements PageStore {

	private final UserScopedJdbc db;
	private final Json json;

	public PageRepository(UserScopedJdbc db, Json json) {
		this.db = db;
		this.json = json;
	}

	@Override
	public void insert(UserId user, Page page) {
		db.sql(user, """
				insert into pages (id, user_id, brand_id, product_id, kind, locale, status, options)
				values (:id, :userId, :brand, :product, :kind, :locale, :status, cast(:options as jsonb))
				""").param("id", page.id()).param("brand", page.brandId()).param("product", page.productId())
				.param("kind", page.kind().name()).param("locale", page.locale()).param("status", page.status().name())
				.param("options", json.write(page.options())).update();
	}

	@Override
	public Optional<Page> find(UserId user, UUID id) {
		return db.sql(user, "select * from pages where user_id = :userId and id = :id").param("id", id).query(this::map).optional();
	}

	@Override
	public List<Page> list(UserId user, UUID productId) {
		return db.sql(user, "select * from pages where user_id = :userId and product_id = :product order by created_at desc, id")
				.param("product", productId).query(this::map).list();
	}

	@Override
	public void save(UserId user, Page page) {
		db.sql(user, """
				update pages set status = :status, stage = :stage, title = :title, draft = cast(:draft as jsonb),
				    report = cast(:report as jsonb), dropped = cast(:dropped as jsonb), images = cast(:images as jsonb),
				    error = :error, updated_at = now()
				where user_id = :userId and id = :id
				""").param("id", page.id()).param("status", page.status().name())
				.param("stage", page.stage() == null ? null : page.stage().name(), Types.VARCHAR).param("title", page.title())
				.param("draft", json.write(page.draft())).param("report", json.write(page.report()))
				.param("dropped", json.write(page.dropped())).param("images", json.write(page.images()))
				.param("error", page.error(), Types.VARCHAR).update();
	}

	@Override
	public boolean delete(UserId user, UUID id) {
		return db.sql(user, "delete from pages where user_id = :userId and id = :id").param("id", id).update() > 0;
	}

	private Page map(ResultSet rs, int row) throws SQLException {
		String stage = rs.getString("stage");
		return new Page(rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class), rs.getObject("product_id", UUID.class),
				PageKind.valueOf(rs.getString("kind")), rs.getString("locale"), JobStatus.valueOf(rs.getString("status")),
				stage == null ? null : PageStage.valueOf(stage), json.read(rs.getString("options"), PageOptions.class),
				json.read(rs.getString("draft"), PageDraft.class), json.read(rs.getString("report"), PageReport.class),
				json.read(rs.getString("dropped"), new TypeReference<List<Dropped>>() { }),
				json.read(rs.getString("images"), new TypeReference<List<String>>() { }), rs.getString("error"),
				rs.getTimestamp("created_at").toInstant());
	}
}
