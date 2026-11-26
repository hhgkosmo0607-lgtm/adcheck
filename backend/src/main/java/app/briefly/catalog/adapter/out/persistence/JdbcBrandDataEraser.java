package app.briefly.catalog.adapter.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import app.briefly.ad.application.port.RequestDataEraser;
import app.briefly.catalog.application.port.BrandDataEraser;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.NotFoundException;

@Repository
public class JdbcBrandDataEraser implements BrandDataEraser {
    private final UserScopedJdbc db;
    private final RequestDataEraser requests;

    public JdbcBrandDataEraser(UserScopedJdbc db, RequestDataEraser requests) {
        this.db = db;
        this.requests = requests;
    }

    @Transactional
    public List<String> erase(UserId user, UUID id) {
        db.sql(user, "select id from brands where user_id = :userId and id = :id for update")
                .param("id", id).query(UUID.class).optional().orElseThrow(() -> new NotFoundException("브랜드"));
        var prefixes = new ArrayList<String>();
        prefixes.add(user + "/brands/" + id + "/");
        // 숨긴 제품도 포함하고, 새 사진·요청이 들어오지 않게 제품을 잠근다.
        db.sql(user, "select id from products where user_id = :userId and brand_id = :id order by id for update")
                .param("id", id).query(UUID.class).list()
                .forEach(p -> prefixes.add(user + "/products/" + p + "/"));
        var ids = db.sql(user, "select id from requests where user_id = :userId and brand_id = :id order by id")
                .param("id", id).query(UUID.class).list();
        for (UUID request : ids) prefixes.addAll(requests.erase(user, request));
        // 연결 이력은 AI 연결도 함께 쓰는 표라 인스타 연결 ID만 골라 지운다.
        db.sql(user, """
                delete from connection_events where user_id = :userId and connection_id in
                    (select id from ig_accounts where user_id = :userId and brand_id = :id)
                """).param("id", id).update();
        db.sql(user, "delete from brands where user_id = :userId and id = :id").param("id", id).update();
        return List.copyOf(prefixes);
    }
}
