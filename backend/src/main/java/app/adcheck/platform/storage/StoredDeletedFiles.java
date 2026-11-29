package app.adcheck.platform.storage;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import app.adcheck.shared.application.port.DeletedFiles;

/** DB 커밋 뒤 파일 정리. 저장소 장애 때문에 완료된 삭제를 실패로 돌리지 않는다. */
@Component
public class StoredDeletedFiles implements DeletedFiles {
    private static final Logger log = LoggerFactory.getLogger(StoredDeletedFiles.class);
    private final FileStorage storage;

    public StoredDeletedFiles(FileStorage storage) { this.storage = storage; }

    public void delete(List<String> prefixes) {
        for (String prefix : prefixes.stream().distinct().toList()) {
            try {
                storage.deleteAll(prefix);
            } catch (RuntimeException e) {
                // 예외 메시지에는 저장소 인증 정보가 섞일 수 있어 경로와 예외 종류만 남긴다.
                log.warn("삭제한 데이터의 파일 정리 실패: {} ({})", prefix, e.getClass().getSimpleName());
            }
        }
    }
}
