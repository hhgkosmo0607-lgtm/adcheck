package app.adcheck.catalog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import app.adcheck.catalog.application.port.*;
import app.adcheck.catalog.domain.Product;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.support.Samples;

/** 지어낸 후기·공백을 바꾼 후기와 페이지 읽기 실패를 막는다. */
class ReviewFinderTest {
    final ProductStore products = mock(ProductStore.class);
    final SalesPageReader pages = mock(SalesPageReader.class);
    final ReviewSuggesterAi ai = mock(ReviewSuggesterAi.class);
    final AiUsageStore usage = mock(AiUsageStore.class);
    final UserId user = new UserId(java.util.UUID.randomUUID());
    final ReviewFinder finder = new ReviewFinder(products, pages, ai, usage);
    void product(String url) { when(products.find(user, Samples.PRODUCT_ID)).thenReturn(Optional.of(new Product(Samples.PRODUCT_ID, Samples.BRAND_ID, "제품", null, url))); }
    @Test void onlyExactPageQuotesSurviveAndUsageIsRecorded() {
        product("https://example.com");
        when(pages.readReviews(any())).thenReturn(new SalesPageReader.Result("후기: 정말 쓰기 편해요", null));
        when(ai.suggest(any())).thenReturn(new ReviewSuggesterAi.Suggested(List.of("정말 쓰기 편해요", "정말쓰기편해요", "다른 후기", "정말 쓰기 편해요"), List.of()));
        assertThat(finder.find(user, Samples.PRODUCT_ID)).containsExactly(new ReviewFinder.ReviewSuggestion("정말 쓰기 편해요", "https://example.com"));
        verify(usage).record(user, null, null, Samples.PRODUCT_ID, List.of(), Outcome.SUCCEEDED);
        verify(pages, never()).read(any());
    }
    @Test void noPageSkipsAi() { product(null); assertThat(finder.find(user, Samples.PRODUCT_ID)).isEmpty(); verifyNoInteractions(pages, ai, usage); }
    @Test void readFailureSkipsAi() { product("https://example.com"); when(pages.readReviews(any())).thenReturn(SalesPageReader.Result.fail("읽기 실패")); assertThat(finder.find(user, Samples.PRODUCT_ID)).isEmpty(); verifyNoInteractions(ai, usage); }
    @Test void aiFailureRecordsUsageAndReturnsEmpty() {
        product("https://example.com"); when(pages.readReviews(any())).thenReturn(new SalesPageReader.Result("페이지", null));
        when(ai.suggest(any())).thenThrow(new ReviewSuggesterAi.Failed(new IllegalStateException("실패"), List.of()));
        assertThat(finder.find(user, Samples.PRODUCT_ID)).isEmpty();
        verify(usage).record(user, null, null, Samples.PRODUCT_ID, List.of(), Outcome.FAILED);
    }
}
