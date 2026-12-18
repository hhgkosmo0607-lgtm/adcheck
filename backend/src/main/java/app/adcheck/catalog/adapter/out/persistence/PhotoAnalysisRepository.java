package app.adcheck.catalog.adapter.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import app.adcheck.catalog.application.port.PhotoAnalysisStore;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.platform.common.Json;
import app.adcheck.platform.common.UserScopedJdbc;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.UserId;

/**
 * 전체 사용자의 대기 사진 식별자만 찾는다. 사진 읽기·결과 쓰기는 사용자 조건을 거친다.
 * 가져가기(claim)는 조건부 UPDATE 한 문장이라, 같은 사진을 두 서버가 동시에 가져가도 하나만 된다.
 * 가져갈 때마다 새 표를 정하고, 기한 늘리기와 결과 저장은 그 표가 맞을 때만 된다 (기한이 지나 다른 서버가 가져간 뒤 늦게 끝난 결과는 버린다).
 */
@Repository
public class PhotoAnalysisRepository implements PhotoAnalysisStore {
    private final JdbcClient queue;
    private final UserScopedJdbc db;
    private final Json json;
    public PhotoAnalysisRepository(JdbcClient queue, UserScopedJdbc db, Json json) {
        this.queue = queue;
        this.db = db;
        this.json = json;
    }

    public List<Pending> pending(int limit, Duration lease) {
        return queue.sql("""
                select a.user_id, a.id from assets a
                join products p on p.id = a.product_id and p.user_id = a.user_id
                where a.analysis_status = 'PENDING' and p.hidden_at is null
                  and (a.analysis_claimed_at is null or a.analysis_claimed_at < now() - make_interval(secs => :lease))
                order by a.created_at, a.id limit :limit
                """).param("limit", limit).param("lease", lease.toSeconds()).query((rs, row) -> new Pending(
                        new UserId(rs.getObject("user_id", UUID.class)), rs.getObject("id", UUID.class))).list();
    }

    public Optional<Asset> pendingPhoto(UserId user, UUID photoId) {
        return db.sql(user, """
                select a.* from assets a join products p on p.id = a.product_id and p.user_id = a.user_id
                where a.user_id = :userId and a.id = :id and a.analysis_status = 'PENDING' and p.hidden_at is null
                """).param("id", photoId).query(this::asset).optional();
    }

    public Optional<Claimed> claim(UserId user, UUID photoId, Duration lease) {
        // 이미 여러 번 가져갔는데(분석 중 서버가 거듭 꺼졌다) 끝나지 않은 사진은 기본 종류로 끝낸다. 분석 전으로 영영 남으면
        // 그 사진을 기다리는 광고 작업도 끝나지 않는다
        db.sql(user, """
                update assets set analysis_status = 'AI', analysis_claim = null
                where user_id = :userId and id = :id and analysis_status = 'PENDING' and analysis_tries >= :max
                  and (analysis_claimed_at is null or analysis_claimed_at < now() - make_interval(secs => :lease))
                """).param("id", photoId).param("max", MAX_TRIES).param("lease", lease.toSeconds()).update();
        return db.sql(user, """
                update assets a set analysis_claimed_at = now(), analysis_claim = gen_random_uuid(), analysis_tries = a.analysis_tries + 1
                where a.user_id = :userId and a.id = :id and a.analysis_status = 'PENDING' and a.analysis_tries < :max
                  and (a.analysis_claimed_at is null or a.analysis_claimed_at < now() - make_interval(secs => :lease))
                  and exists (select 1 from products p where p.id = a.product_id and p.user_id = :userId and p.hidden_at is null)
                returning a.*
                """).param("id", photoId).param("lease", lease.toSeconds()).param("max", MAX_TRIES)
                .query((rs, row) -> new Claimed(asset(rs, row), rs.getObject("analysis_claim", UUID.class))).optional();
    }

    public boolean renew(UserId user, UUID photoId, UUID token) {
        return db.sql(user, """
                update assets set analysis_claimed_at = now()
                where user_id = :userId and id = :id and analysis_claim = :token and analysis_status = 'PENDING'
                """).param("id", photoId).param("token", token).update() == 1;
    }

    private Asset asset(ResultSet rs, int row) throws SQLException {
        return new Asset(
                rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class), rs.getObject("product_id", UUID.class),
                Asset.Kind.valueOf(rs.getString("kind")), rs.getString("storage_path"), rs.getString("content_type"),
                rs.getString("original_name"), json.read(rs.getString("focus"), PhotoFocus.class),
                Asset.AnalysisStatus.valueOf(rs.getString("analysis_status")));
    }

    public boolean complete(UserId user, Asset analyzed, UUID token) {
        return db.sql(user, """
                update assets a set kind = :kind, focus = cast(:focus as jsonb), analysis_status = :state
                where a.user_id = :userId and a.id = :id and a.analysis_status = 'PENDING' and a.analysis_claim = :token
                and exists (select 1 from products p where p.id = a.product_id and p.user_id = :userId and p.hidden_at is null)
                """).param("id", analyzed.id()).param("kind", analyzed.kind().name())
                .param("focus", analyzed.focus() == null ? null : json.write(analyzed.focus()))
                .param("state", analyzed.analysisStatus().name()).param("token", token).update() == 1;
    }
}
