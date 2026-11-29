package app.adcheck.account.domain;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

class PkceTest {
    @Test void matchesS256ReferenceAndHidesVerifier() {
        var pkce = new Pkce("state", "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk");
        assertThat(pkce.challenge()).isEqualTo("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM");
        assertThat(pkce.toString()).doesNotContain(pkce.verifier());
    }

    @Test void makesIndependentUrlSafeValues() {
        var first = Pkce.create();
        var second = Pkce.create();
        assertThat(first.state()).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(first.verifier()).isNotEqualTo(second.state());
        assertThat(first.verifier()).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(second.verifier());
    }
}
