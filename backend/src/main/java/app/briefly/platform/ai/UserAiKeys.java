package app.briefly.platform.ai;

import java.util.Optional;
import app.briefly.shared.domain.UserId;

/** 사용자 키 저장 방식은 구현체가 정한다. AI 호출부는 계정 모듈을 모른다. */
public interface UserAiKeys {
    record Key(String value, String revision) {
        @Override public String toString() { return "UserAiKey[비공개]"; }
    }
    Optional<Key> openRouter(UserId user);
    void needsAttention(UserId user, Key key);
    void used(UserId user, Key key);
}
