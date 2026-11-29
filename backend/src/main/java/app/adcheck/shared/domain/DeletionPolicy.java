package app.adcheck.shared.domain;

import java.util.List;
import app.adcheck.shared.domain.error.ConflictException;

/** 대기 중인 작업도 곧 시작할 수 있으므로 제작·게시가 끝나야 지운다. */
public final class DeletionPolicy {
    private DeletionPolicy() {}

    public static void requireIdle(List<String> statuses) {
        if (statuses.stream().anyMatch(s -> "QUEUED".equals(s) || "RUNNING".equals(s))) {
            throw new ConflictException("만들거나 게시하는 중에는 지울 수 없어요. 작업이 끝난 뒤 다시 해주세요");
        }
    }
}
