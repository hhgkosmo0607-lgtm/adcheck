package app.adcheck.publishing.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.publishing.application.port.PostStore;
import app.adcheck.publishing.domain.Post;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;

@Repository
public class PostRepository implements PostStore {

	private final UserScopedJdbc db;

	public PostRepository(UserScopedJdbc db) {
		this.db = db;
	}

	public UUID create(UserId user, UUID contentId, UUID igAccountId) {
		try {
		return db.sql(user, """
				insert into posts (user_id, content_id, ig_account_id, status) values (:userId, :contentId, :acc, 'QUEUED')
				returning id
				""").param("contentId", contentId).param("acc", igAccountId).query(UUID.class).single();
		} catch (org.springframework.dao.DuplicateKeyException e) {
			throw new ConflictException("지금 게시하고 있습니다");
		}
	}

	public void published(UserId user, UUID id, String mediaId, String permalink) {
		db.sql(user, """
				update posts set status = 'PUBLISHED', ig_media_id = :media, permalink = :link, published_at = now(), error = null
				where user_id = :userId and id = :id
				""").param("media", mediaId).param("link", permalink).param("id", id).update();
	}

	/** 아직 진행 중인 게시만 실패로 바꾼다 (먼저 남긴 실패 이유를 덮어쓰지 않는다). */
	public void failed(UserId user, UUID id, String error) {
		db.sql(user, """
				update posts set status = 'FAILED', error = :error
				where user_id = :userId and id = :id and status = 'QUEUED'
				""")
				.param("error", error).param("id", id).update();
	}

	/** 하루 한도 등으로 미룸: 진행 중으로 두고 다시 시도할 시각과 이유를 남긴다. */
	public void deferred(UserId user, UUID id, String reason, OffsetDateTime retryAt) {
		db.sql(user, """
				update posts set error = :error, scheduled_at = :at
				where user_id = :userId and id = :id and status = 'QUEUED'
				""").param("error", reason).param("at", retryAt).param("id", id).update();
	}

	public Optional<Post> find(UserId user, UUID id) {
		return db.sql(user, "select * from posts where user_id = :userId and id = :id").param("id", id)
				.query(PostRepository::map).optional();
	}

	/** 이 요청의 어느 버전이든 인스타에 게시됐는지 (되돌린 뒤에도 "게시 완료"로 남도록) */
	public boolean anyPublished(UserId user, UUID requestId) {
		return db.sql(user, """
				select exists (select 1 from posts p join contents c on c.id = p.content_id
				    where p.user_id = :userId and c.request_id = :requestId and p.status = 'PUBLISHED')
				""").param("requestId", requestId).query(Boolean.class).single();
	}

	public List<Post> forContent(UserId user, UUID contentId) {
		return db.sql(user, "select * from posts where user_id = :userId and content_id = :contentId order by created_at desc")
				.param("contentId", contentId).query(PostRepository::map).list();
	}

	private static Post map(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
		return new Post(rs.getObject("id", UUID.class), rs.getObject("content_id", UUID.class),
				rs.getObject("ig_account_id", UUID.class), Post.Status.valueOf(rs.getString("status")), rs.getString("ig_media_id"),
				rs.getString("permalink"), rs.getString("error"), rs.getObject("created_at", OffsetDateTime.class),
				rs.getObject("published_at", OffsetDateTime.class), rs.getObject("scheduled_at", OffsetDateTime.class));
	}
}
