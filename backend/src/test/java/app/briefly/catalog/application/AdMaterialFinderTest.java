package app.briefly.catalog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.context.AdMaterial;
import app.briefly.catalog.application.port.FactSuggesterAi;
import app.briefly.catalog.application.port.PhotoReader;
import app.briefly.catalog.application.port.SalesPageReader;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.ai.Stage;
import app.briefly.support.Samples;

/** 읽기·AI 실패는 빈 재료로 끝나며 호출 비용은 재료 단계로 기록한다. */
class AdMaterialFinderTest {
    final PhotoReader photos = mock(PhotoReader.class);
    final SalesPageReader pages = mock(SalesPageReader.class);
    final FactSuggesterAi ai = mock(FactSuggesterAi.class);
    final AiUsageStore usage = mock(AiUsageStore.class);
    final UserId user = new UserId(UUID.randomUUID());
    final UUID request = UUID.randomUUID();
    final AdMaterialFinder finder = new AdMaterialFinder(photos, pages, ai, usage);
    final LlmUsage call = new LlmUsage(Stage.FACTS, "fake", 10, 20, 3, BigDecimal.ZERO, 5);
    final LlmUsage recorded = new LlmUsage(Stage.MATERIALS, "fake", 10, 20, 3, BigDecimal.ZERO, 5);

    @Test void noLinkOrPhotoSkipsAi() {
        var ctx = new AdContext(Samples.brand(), Samples.product().withSalesUrl(null), Samples.facts(), List.of());
        assertThat(finder.find(user, request, ctx)).isEmpty();
        verifyNoInteractions(photos, pages, ai, usage);
    }

    @Test void pageFailureSkipsAi() {
        when(pages.read(any())).thenThrow(new IllegalStateException("읽기 실패"));
        assertThat(finder.find(user, request, Samples.ctx())).isEmpty();
        verifyNoInteractions(ai, usage);
    }

    @Test void successCallsOnceAndRecordsMaterialsStage() {
        when(pages.read(any())).thenReturn(new SalesPageReader.Result("파란 색감", null));
        when(ai.suggest(any(), any(), any())).thenReturn(new FactSuggesterAi.Suggested(List.of(
                new FactSuggesterAi.Suggestion("파란 색감", null, FactSuggesterAi.Source.PAGE, "파란 색감")), List.of(call)));
        assertThat(finder.find(user, request, Samples.ctx())).containsExactly(
                new AdMaterial("파란 색감", AdMaterial.Source.PAGE, "파란 색감"));
        verify(ai, times(1)).suggest(any(), eq("파란 색감"), eq(List.of()));
        verify(usage).record(user, request, null, Samples.PRODUCT_ID, List.of(recorded), Outcome.SUCCEEDED);
    }

    @Test void photoOnlyStillCallsAiWhenPageFails() {
        var ctx = mock(AdContext.class);
        when(ctx.products()).thenReturn(List.of(Samples.product()));
        when(ctx.photos()).thenReturn(List.of(mock(AdPhoto.class)));
        when(ctx.facts()).thenReturn(List.of());
        var image = new PhotoReader.Photo(new byte[]{1}, "image/jpeg");
        when(photos.photos(ctx)).thenReturn(List.of(image));
        when(pages.read(any())).thenReturn(SalesPageReader.Result.fail("읽기 실패"));
        when(ai.suggest(ctx, null, List.of(image))).thenReturn(new FactSuggesterAi.Suggested(List.of(
                new FactSuggesterAi.Suggestion("파란 색감", null, FactSuggesterAi.Source.PHOTO, null)), List.of(call)));
        assertThat(finder.find(user, request, ctx)).containsExactly(new AdMaterial("파란 색감", AdMaterial.Source.PHOTO, null));
        verify(ai).suggest(ctx, null, List.of(image));
    }

    @Test void aiFailureRecordsUsageAndReturnsEmpty() {
        when(pages.read(any())).thenReturn(new SalesPageReader.Result("파란 색감", null));
        when(ai.suggest(any(), any(), any())).thenThrow(new FactSuggesterAi.Failed(new IllegalStateException("실패"), List.of(call)));
        assertThat(finder.find(user, request, Samples.ctx())).isEmpty();
        verify(usage).record(user, request, null, Samples.PRODUCT_ID, List.of(recorded), Outcome.FAILED);
    }
}
