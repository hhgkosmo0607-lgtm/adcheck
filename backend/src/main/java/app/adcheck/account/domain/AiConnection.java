package app.adcheck.account.domain;

import java.time.OffsetDateTime;

/** 화면에 보여 줄 연결 정보. 원본 키와 암호문은 포함하지 않는다. */
public record AiConnection(String provider, String status, String keyLast4,
        OffsetDateTime connectedAt, OffsetDateTime lastUsedAt) {
}
