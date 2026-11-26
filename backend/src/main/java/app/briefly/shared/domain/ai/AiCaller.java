package app.briefly.shared.domain.ai;

import java.util.Optional;

import app.briefly.shared.domain.UserId;

/** 요청·작업·사진 분석의 AI 호출자. 범위가 끝나면 자동으로 사라진다. */
public final class AiCaller {
    public static final ScopedValue<UserId> USER = ScopedValue.newInstance();
    private AiCaller() { }

    /** 지금 범위의 호출자. 범위 밖이면 빈 값 (ScopedValue.orElse는 null을 받지 않는다) */
    public static Optional<UserId> current() {
        return USER.isBound() ? Optional.of(USER.get()) : Optional.empty();
    }
}
