package app.adcheck.catalog.adapter.out.persistence;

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

/** 전체 사용자의 대기 사진 식별자만 찾는다. 사진 읽기·결과 쓰기는 사용자 조건을 거친다. */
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

    public List<Pending> pending(int limit) {
        return queue.sql("""
                select a.user_id, a.id from assets a
                join products p on p.id = a.product_id and p.user_id = a.user_id
                where a.analysis_status = 'PENDING' and p.hidden_at is null
                order by a.created_at, a.id limit :limit
                """).param("limit", limit).query((rs, row) -> new Pending(
                        new UserId(rs.getObject("user_id", UUID.class)), rs.getObject("id", UUID.class))).list();
    }

    public Optional<Asset> pendingPhoto(UserId user, UUID photoId) {
        return db.sql(user, """
                select a.* from assets a join products p on p.id = a.product_id and p.user_id = a.user_id
                where a.user_id = :userId and a.id = :id and a.analysis_status = 'PENDING' and p.hidden_at is null
                """).param("id", photoId).query((rs, row) -> new Asset(
                        rs.getObject("id", UUID.class), rs.getObject("brand_id", UUID.class), rs.getObject("product_id", UUID.class),
                        Asset.Kind.valueOf(rs.getString("kind")), rs.getString("storage_path"), rs.getString("content_type"),
                        rs.getString("original_name"), json.read(rs.getString("focus"), PhotoFocus.class),
                        Asset.AnalysisStatus.valueOf(rs.getString("analysis_status")))).optional();
    }

    public void complete(UserId user, Asset analyzed) {
        db.sql(user, """
                update assets a set kind = :kind, focus = cast(:focus as jsonb), analysis_status = :state
                where a.user_id = :userId and a.id = :id and a.analysis_status = 'PENDING'
                and exists (select 1 from products p where p.id = a.product_id and p.user_id = :userId and p.hidden_at is null)
                """).param("id", analyzed.id()).param("kind", analyzed.kind().name())
                .param("focus", analyzed.focus() == null ? null : json.write(analyzed.focus()))
                .param("state", analyzed.analysisStatus().name()).update();
    }
}
