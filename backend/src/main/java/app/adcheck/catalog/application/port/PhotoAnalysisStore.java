package app.adcheck.catalog.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.UserId;

/** DB에 남은 분석 전 사진을 찾고, 아직 분석 전일 때만 결과를 저장한다. */
public interface PhotoAnalysisStore {
    record Pending(UserId user, UUID photoId) {}
    List<Pending> pending(int limit);
    Optional<Asset> pendingPhoto(UserId user, UUID photoId);
    void complete(UserId user, Asset analyzed);
}
