package app.briefly.ad.adapter.out.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import app.briefly.ad.application.port.RequestDataEraser;
import app.briefly.platform.common.UserScopedJdbc;
import app.briefly.shared.domain.DeletionPolicy;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.NotFoundException;

@Repository
public class JdbcRequestDataEraser implements RequestDataEraser {
    private final UserScopedJdbc db;
    public JdbcRequestDataEraser(UserScopedJdbc db) { this.db = db; }

    @Transactional
    public List<String> erase(UserId user, UUID id) {
        // 부모를 잠그면 새 작업·버전의 외래키 검사가 기다린다. 남의 요청은 잠그지도 않는다.
        db.sql(user, "select id from requests where user_id = :userId and id = :id for update")
                .param("id", id).query(UUID.class).optional().orElseThrow(() -> new NotFoundException("광고"));
        var contents = db.sql(user, "select id from contents where user_id = :userId and request_id = :id order by id for update")
                .param("id", id).query(UUID.class).list();
        // 결과물도 잠가 새 게시 기록이 검사와 삭제 사이에 들어오는 것을 막는다.
        var statuses = db.sql(user, """
                select status from jobs where user_id = :userId and request_id = :id
                union all select status from requests where user_id = :userId and id = :id
                union all select p.status from posts p join contents c on c.id = p.content_id
                    where p.user_id = :userId and c.user_id = :userId and c.request_id = :id
                """).param("id", id).query(String.class).list();
        DeletionPolicy.requireIdle(statuses);
        // 끝난 작업은 요청 연결만 비워 남긴다 (V28). 하루 제작 한도를 작업 수로 세기 때문에 지워서 한도가 풀리면 안 된다.
        db.sql(user, "delete from requests where user_id = :userId and id = :id").param("id", id).update();
        return contents.stream().map(c -> user + "/contents/" + c + "/").toList();
    }
}
