package app.adcheck.catalog.application.port;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.UserId;

/**
 * DB에 남은 분석 전 사진을 찾고, 가져간 표가 맞을 때만 결과를 저장한다.
 * 분석은 claim으로 표를 받은 서버만 한다. 분석하는 동안 renew로 기한을 늘리고, 기한이 지나면 다른 서버가 가져간다.
 */
public interface PhotoAnalysisStore {
    /** 한 사진을 가져갈 수 있는 최대 횟수. 분석 중 서버가 거듭 꺼진 사진은 그 뒤 기본 종류로 끝낸다 */
    int MAX_TRIES = 3;
    record Pending(UserId user, UUID photoId) {}
    /** 가져간 사진과 그 표 */
    record Claimed(Asset photo, UUID token) {}
    /** 분석 전이고 아무도 가져가지 않았거나 기한(lease)이 지난 사진 */
    List<Pending> pending(int limit, Duration lease);
    /** 분석 전 사진 (다른 서버가 가져갔어도 나온다) */
    Optional<Asset> pendingPhoto(UserId user, UUID photoId);
    /** 분석 전이고 아무도 가져가지 않은(또는 기한이 지난) 사진을 DB 한 문장으로 가져가고 새 표를 받는다. 다른 서버가 가졌으면 빈 값 */
    Optional<Claimed> claim(UserId user, UUID photoId, Duration lease);
    /** 분석하는 동안 기한을 늘린다. @return 아직 이 표로 가졌으면 true */
    boolean renew(UserId user, UUID photoId, UUID token);
    /** 표가 맞고 아직 분석 전일 때만 결과를 저장한다. @return 저장했으면 true */
    boolean complete(UserId user, Asset analyzed, UUID token);
}
