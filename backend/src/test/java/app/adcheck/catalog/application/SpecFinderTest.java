package app.adcheck.catalog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import app.adcheck.catalog.application.port.*;
import app.adcheck.catalog.domain.Product;
import app.adcheck.catalog.domain.SpecCandidates;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.*;
import app.adcheck.shared.domain.ProductSpecs.SpecLine;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.error.NotFoundException;
import app.adcheck.support.Samples;

/** 표 우선·원문 검사·저장하지 않음·사용자 격리를 확인한다. */
class SpecFinderTest {
    final ProductStore products = mock(ProductStore.class);
    final SalesPageReader pages = mock(SalesPageReader.class);
    final SpecSuggesterAi ai = mock(SpecSuggesterAi.class);
    final AiUsageStore usage = mock(AiUsageStore.class);
    final UserId user = new UserId(UUID.randomUUID());
    final SpecFinder finder = new SpecFinder(products, pages, ai, usage);
    void product(String url) { when(products.find(user, Samples.PRODUCT_ID)).thenReturn(Optional.of(new Product(Samples.PRODUCT_ID, Samples.BRAND_ID, "제품", null, url))); }
    @Test void tableSkipsAiAndDoesNotSave() {
        product("https://fixture.invalid/product");
        var lines = List.of(new SpecLine("소재", "면"));
        when(pages.read(any())).thenReturn(new SalesPageReader.Result("소재 면", null, lines));
        assertThat(finder.find(user, Samples.PRODUCT_ID)).isEqualTo(new SpecFinder.SpecSuggestions(
                List.of(new SpecCandidates.SpecCandidate("소재", "면", true, false)), "table"));
        verifyNoInteractions(ai, usage);
        verify(products, never()).setSpecs(any(), any(), any());
    }
    @Test void aiOnlyKeepsVerbatimValuesAndRecordsUsage() {
        product("https://fixture.invalid/product");
        when(pages.read(any())).thenReturn(new SalesPageReader.Result("소재: 면 100%\n무게: 300g\n참고 수치: 320g", null));
        when(ai.suggest(any())).thenReturn(new SpecSuggesterAi.Suggested(List.of(new SpecLine("소재", "면 100%"), new SpecLine("무게", "320g")), List.of()));
        assertThat(finder.find(user, Samples.PRODUCT_ID).lines()).containsExactly(new SpecCandidates.SpecCandidate("소재", "면 100%", true, false));
        verify(usage).record(user, null, null, Samples.PRODUCT_ID, List.of(), Outcome.SUCCEEDED);
    }
    @Test void failureRecordsUsage() {
        product("https://fixture.invalid/product");
        when(pages.read(any())).thenReturn(new SalesPageReader.Result("읽은 본문", null));
        when(ai.suggest(any())).thenThrow(new SpecSuggesterAi.Failed(new IllegalArgumentException(), List.of()));
        assertThat(finder.find(user, Samples.PRODUCT_ID).lines()).isEmpty();
        verify(usage).record(user, null, null, Samples.PRODUCT_ID, List.of(), Outcome.FAILED);
    }
    @Test void missingUrlAndReadFailureSkipAi() {
        product(null); assertThat(finder.find(user, Samples.PRODUCT_ID).lines()).isEmpty();
        product("https://fixture.invalid/product"); when(pages.read(any())).thenReturn(SalesPageReader.Result.fail("실패"));
        assertThat(finder.find(user, Samples.PRODUCT_ID).lines()).isEmpty(); verifyNoInteractions(ai, usage);
    }
    @Test void otherUsersProductIsNotFoundBeforeReading() {
        assertThatThrownBy(() -> finder.find(user, Samples.PRODUCT_ID)).isInstanceOf(NotFoundException.class);
        verifyNoInteractions(pages, ai);
    }
}
