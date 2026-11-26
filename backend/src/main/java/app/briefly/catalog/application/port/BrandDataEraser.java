package app.briefly.catalog.application.port;

import java.util.List;
import java.util.UUID;
import app.briefly.shared.domain.UserId;

/** 소유권·진행 작업 확인과 DB 삭제를 한 트랜잭션으로 마친 뒤 지울 폴더를 돌려준다. */
public interface BrandDataEraser {
    List<String> erase(UserId user, UUID id);
}
