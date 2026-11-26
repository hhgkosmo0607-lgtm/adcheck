package app.briefly.catalog.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.catalog.application.port.BrandStore;
import app.briefly.catalog.domain.Asset;
import app.briefly.shared.domain.PhotoFocus;
import app.briefly.shared.domain.UserId;

/** 렌더링도 같은 분석 실행기를 기다리고, 로고·이미 있는 초점은 그대로 쓴다. */
class PhotoFocusFillerTest {
    final PhotoAnalysis analysis = mock(PhotoAnalysis.class);
    final BrandStore brands = mock(BrandStore.class);
    final PhotoFocusFiller filler = new PhotoFocusFiller(analysis, brands);
    final UserId user = new UserId(UUID.randomUUID());

    @Test void waitsForAnalysisAndReadsSavedFocus() {
        var photo = photo(AdPhoto.Kind.PRODUCT, null);
        var focus = new PhotoFocus(0.2, 0.1, 0.5, 0.8);
        when(analysis.analyze(user, photo.id())).thenReturn(CompletableFuture.completedFuture(null));
        when(brands.asset(user, photo.id())).thenReturn(Optional.of(new Asset(photo.id(), photo.brandId(), photo.productId(),
                Asset.Kind.PRODUCT, "p.jpg", "image/jpeg", "p.jpg", focus)));
        assertThat(filler.find(user, photo, new byte[]{1})).isEqualTo(focus);
        var order = inOrder(analysis, brands);
        order.verify(analysis).analyze(user, photo.id());
        order.verify(brands).asset(user, photo.id());
    }

    @Test void missingPhotoHasNoFocus() {
        var photo = photo(AdPhoto.Kind.PRODUCT, null);
        when(analysis.analyze(user, photo.id())).thenReturn(CompletableFuture.completedFuture(null));
        assertThat(filler.find(user, photo, new byte[]{1})).isNull();
    }

    @Test void logoAndKnownFocusDoNotAnalyze() {
        var focus = new PhotoFocus(0.2, 0.1, 0.5, 0.8);
        assertThat(filler.find(user, photo(AdPhoto.Kind.PRODUCT, focus), new byte[]{1})).isEqualTo(focus);
        assertThat(filler.find(user, photo(AdPhoto.Kind.LOGO, null), new byte[]{1})).isNull();
        verifyNoInteractions(analysis, brands);
    }

    private static AdPhoto photo(AdPhoto.Kind kind, PhotoFocus focus) {
        return new AdPhoto(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), kind, "p.jpg", "image/jpeg", "p.jpg", focus);
    }
}
