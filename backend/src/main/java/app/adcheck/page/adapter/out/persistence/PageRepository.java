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
import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.JobLeaseLost;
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

	/**
	 * 글 저장. 작업 안이면 그 작업을 아직 가졌는지 같은 문장에서 확인한다 (작업 줄을 잠그고 표를 본다).
	 * 다른 서버가 회수해 갔으면 저장하지 않고 JobLeaseLost (늦게 끝난 처리가 회수한 쪽 결과를 덮지 않는다).
	 * @return 글이 있어 저장했으면 true, 지워져 없으면 false
	 */
	@Override
	public boolean save(UserId user, Page page) {
		var lease = JobLease.current();
		String sql = lease.isEmpty() ? "update pages set " + SET + " where user_id = :userId and id = :id" : """
				with lease as (
				    select id from jobs where id = :jobId and status = 'RUNNING' and claim_token = :token for update),
				saved as (
				    update pages set %s
				    where user_id = :userId and id = :id and exists (select 1 from lease)
				    returning id)
				select (select count(*) from lease) as leased, (select count(*) from saved) as saved
				""".formatted(SET);
		var statement = db.sql(user, sql).param("id", page.id()).param("status", page.status().name())
				.param("stage", page.stage() == null ? null : page.stage().name(), Types.VARCHAR).param("title", page.title())
				.param("draft", json.write(page.draft())).param("report", json.write(page.report()))
				.param("dropped", json.write(page.dropped())).param("images", json.write(page.images()))
				.param("error", page.error(), Types.VARCHAR);
		if (lease.isEmpty()) return statement.update() > 0;
		var saved = statement.param("jobId", lease.get().jobId()).param("token", lease.get().token())
				.query((rs, row) -> new long[] { rs.getLong("leased"), rs.getLong("saved") }).single();
		if (saved[0] == 0) throw new JobLeaseLost(lease.get());
		return saved[1] > 0;
	}

	private static final String SET = """
			status = :status, stage = :stage, title = :title, draft = cast(:draft as jsonb),
			report = cast(:report as jsonb), dropped = cast(:dropped as jsonb), images = cast(:images as jsonb),
			error = :error, updated_at = now()""";

	@Override
	public void saveReportIfUnchanged(UserId user, Page checked, PageReport report) {
		// 예전 구역에는 새 선택 필드(sceneQuery, stockPhoto)가 없다. 누락과 null만 같게 본다.
		db.sql(user, """
				update pages set report = cast(:report as jsonb), updated_at = now()
				where user_id = :userId and id = :id and status = :status
				    and jsonb_strip_nulls(draft) = jsonb_strip_nulls(cast(:draft as jsonb)) and images = cast(:images as jsonb) and report = cast(:previous as jsonb)
				""").param("id", checked.id()).param("status", checked.status().name())
				.param("draft", json.write(checked.draft())).param("images", json.write(checked.images()))
				.param("previous", json.write(checked.report())).param("report", json.write(report)).update();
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
