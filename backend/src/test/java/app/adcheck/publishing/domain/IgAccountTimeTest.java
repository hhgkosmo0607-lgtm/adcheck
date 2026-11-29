package app.adcheck.publishing.domain;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 만료 시각과 같으면 게시를 막고, 만료 전만 허용한다. */
class IgAccountTimeTest {
    @Test void expiryUsesTheGivenInstant() {
        var expiry = OffsetDateTime.parse("2026-10-22T12:00:00+09:00");
        var account = new IgAccount(null, null, null, null, null, null, null, null, null, null,
                List.of(), expiry, IgAccount.Status.CONNECTED, true);
        assertThat(account.canPublish(expiry.minusNanos(1))).isTrue();
        assertThat(account.canPublish(expiry)).isFalse();
        assertThat(account.canPublish(expiry.plusNanos(1))).isFalse();
        assertThat(account.canPublish(expiry.withOffsetSameInstant(java.time.ZoneOffset.UTC))).isFalse();
    }
}
