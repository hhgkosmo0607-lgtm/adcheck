package app.adcheck.platform.browser;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 광고·분석·미리 받기 요청은 막고, 쇼핑몰 자신의 후기 요청은 통과시킨다. */
class TrackersTest {
    @Test void adsAndAnalyticsAreBlocked() {
        assertThat(Trackers.blocks("https://www.googletagmanager.com/gtm.js?id=x", Map.of())).isTrue();
        assertThat(Trackers.blocks("https://analytics.google.com/g/collect?v=2", Map.of())).isTrue();
        assertThat(Trackers.blocks("https://connect.facebook.net/en_US/fbevents.js", Map.of())).isTrue();
        assertThat(Trackers.blocks("https://www.google.com/recaptcha/enterprise.js", Map.of())).isTrue();
        assertThat(Trackers.blocks("https://shop.example.com/cart?_rsc=1", Map.of("next-router-prefetch", "1"))).isTrue();
    }
    @Test void shopRequestsPass() {
        assertThat(Trackers.blocks("https://arcteryx.co.kr/api/proxy/api/reviews/product/686511?page=1", Map.of())).isFalse();
        assertThat(Trackers.blocks("https://arcteryx.co.kr/_next/static/chunks/main.js", Map.of())).isFalse();
        assertThat(Trackers.blocks("https://review-api.crema.me/reviews", Map.of())).isFalse();
        assertThat(Trackers.blocks("https://fakedaum.net/x", Map.of())).isFalse();
    }
}
