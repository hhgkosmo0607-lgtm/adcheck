package app.adcheck.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import app.adcheck.shared.domain.PhotoFocus;

class AssetTest {
    final Asset pending = new Asset(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), Asset.Kind.PRODUCT,
            "p.jpg", "image/jpeg", "p.jpg", null, Asset.AnalysisStatus.PENDING);
    final PhotoFocus focus = new PhotoFocus(0.2, 0.1, 0.5, 0.8);

    @Test void onlyPendingPhotoAcceptsAi() {
        var done = pending.analyzed(Asset.Kind.DETAIL, focus);
        assertThat(done.analysisStatus()).isEqualTo(Asset.AnalysisStatus.AI);
        assertThat(done.focus()).isEqualTo(focus);
        assertThat(done.analyzed(Asset.Kind.SCENE, null)).isSameAs(done);
        assertThat(pending.needsAnalysis()).isTrue();
    }

    @Test void manualKindProtectsEvenSameKindFromAi() {
        var manual = pending.withUserKind(pending.kind());
        assertThat(manual.analysisStatus()).isEqualTo(Asset.AnalysisStatus.USER);
        assertThat(manual.analyzed(Asset.Kind.DETAIL, focus)).isSameAs(manual);
    }
}
