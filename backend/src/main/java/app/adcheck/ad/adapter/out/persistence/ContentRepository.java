package app.adcheck.ad.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;

import app.adcheck.ad.adapter.ProblemJson;
import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.write.Plan;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.platform.common.Json;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.LlmUsage;

@Repository
public class ContentRepository implements ContentStore {

	private final UserScopedJdbc db;
	private final Json json;

	public ContentRepository(UserScopedJdbc db, Json json) {
		this.db = db;
		this.json = json;
	}

	public int nextVersion(UserId user, UUID requestId) {
		return db.sql(user, """
				select coalesce(max(version), 0) + 1 from contents where user_id = :userId and request_id = :requestId
				""").param("requestId", requestId).query(Integer.class).single();
	}

	public void insert(UserId user, UUID id, UUID requestId, int version, Plan plan, CopyResult copy,
			List<String> cardPaths, List<LlmUsage> usage, long durationMs, PhotoPlan photoPlan, CardDesign design, List<CopyNotice> notices) {
		insert(user, id, requestId, version, plan, copy, cardPaths, usage, durationMs, photoPlan, !copy.hasGeneralKnowledge(),
				Content.Origin.GENERATE, null, design, notices);
	}

	/**
	 * @param knowledgeConfirmed 일반 지식 문장을 사용자가 이미 확인했는지 (문장 고치기에서 그 문장을 안 건드렸으면 유지)
	 * @param notices            코드가 정리한 곳 안내
	 */
	public void insert(UserId user, UUID id, UUID requestId, int version, Plan plan, CopyResult copy,
			List<String> cardPaths, List<LlmUsage> usage, long durationMs, PhotoPlan photoPlan, boolean knowledgeConfirmed,
			Content.Origin origin, String note, CardDesign design, List<CopyNotice> notices) {
		db.sql(user, """
				insert into contents (id, user_id, request_id, version, plan, copy, card_paths, caption, knowledge_confirmed,
				    usage, duration_ms, photo_plan, origin, note, design, notices)
				values (:id, :userId, :requestId, :version, cast(:plan as jsonb), cast(:copy as jsonb),
				    cast(:paths as jsonb), :caption, :confirmed, cast(:usage as jsonb), :ms, cast(:photoPlan as jsonb),
				    :origin, :note, cast(:design as jsonb), cast(:notices as jsonb))
				""").param("id", id).param("requestId", requestId).param("version", version)
				.param("plan", json.write(plan)).param("copy", json.write(copy)).param("paths", json.write(cardPaths))
				.param("caption", copy.caption()).param("confirmed", knowledgeConfirmed)
				.param("usage", json.write(usage)).param("ms", durationMs)
				.param("photoPlan", photoPlan == null ? null : json.write(photoPlan))
				.param("origin", origin.name()).param("note", note)
				.param("design", design == null ? null : json.write(design))
				.param("notices", json.write(notices == null ? List.of() : notices)).update();
	}

	public void insertReview(UserId user, UUID contentId, ReviewRound r) {
		db.sql(user, """
				insert into reviews (user_id, content_id, round, passed, issues)
				values (:userId, :contentId, :round, :passed, cast(:issues as jsonb))
				""").param("contentId", contentId).param("round", r.round()).param("passed", r.passed())
				.param("issues", json.write(r.issues() == null ? null : r.issues().stream().map(ProblemJson::of).toList())).update();
	}

	public List<ReviewRound> reviews(UserId user, UUID contentId) {
		return db.sql(user, "select * from reviews where user_id = :userId and content_id = :contentId order by round")
				.param("contentId", contentId)
				.query((rs, i) -> new ReviewRound(rs.getInt("round"), rs.getBoolean("passed"),
						readIssues(rs.getString("issues"))))
				.list();
	}

	public Optional<Content> find(UserId user, UUID id) {
		return db.sql(user, "select * from contents where user_id = :userId and id = :id").param("id", id)
				.query(this::map).optional();
	}

	@Override
	public void linkJob(UserId user, UUID contentId, UUID jobId) {
		db.sql(user, "update contents set job_id = :jobId where user_id = :userId and id = :id").param("jobId", jobId).param("id", contentId)
				.update();
	}

	@Override
	public Optional<Content> madeBy(UserId user, UUID jobId) {
		return db.sql(user, "select * from contents where user_id = :userId and job_id = :jobId order by version desc limit 1")
				.param("jobId", jobId).query(this::map).optional();
	}

	/** 버전 기록: 최신이 먼저 */
	public List<Content> versions(UserId user, UUID requestId) {
		return db.sql(user, "select * from contents where user_id = :userId and request_id = :requestId order by version desc")
				.param("requestId", requestId).query(this::map).list();
	}

	public Optional<Content> byVersion(UserId user, UUID requestId, int version) {
		return db.sql(user, "select * from contents where user_id = :userId and request_id = :requestId and version = :version")
				.param("requestId", requestId).param("version", version).query(this::map).optional();
	}

	public Optional<Content> latest(UserId user, UUID requestId) {
		return db.sql(user, """
				select * from contents where user_id = :userId and request_id = :requestId order by version desc limit 1
				""").param("requestId", requestId).query(this::map).optional();
	}

	public boolean confirmKnowledge(UserId user, UUID id) {
		return db.sql(user, "update contents set knowledge_confirmed = true where user_id = :userId and id = :id")
				.param("id", id).update() == 1;
	}

	private Content map(ResultSet rs, int row) throws SQLException {
		return new Content(rs.getObject("id", UUID.class), rs.getObject("request_id", UUID.class),
				rs.getInt("version"), json.read(rs.getString("plan"), Plan.class),
				json.read(rs.getString("copy"), CopyResult.class),
				json.read(rs.getString("card_paths"), new TypeReference<List<String>>() {
				}), rs.getBoolean("knowledge_confirmed"),
				json.read(rs.getString("usage"), new TypeReference<List<LlmUsage>>() {
				}), rs.getObject("duration_ms", Long.class), json.read(rs.getString("photo_plan"), PhotoPlan.class),
				Content.Origin.valueOf(rs.getString("origin")), rs.getString("note"),
				json.read(rs.getString("design"), CardDesign.class), rs.getObject("created_at", OffsetDateTime.class),
				json.read(rs.getString("notices"), new TypeReference<List<CopyNotice>>() {
				}));
	}
	private List<Problem> readIssues(String value) {
		List<ProblemJson> issues = json.read(value, new TypeReference<>() {});
		return issues == null ? null : issues.stream().map(ProblemJson::toDomain).toList();
	}

}
