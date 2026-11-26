package app.briefly.catalog.application;

import java.util.List;
import java.util.UUID;
import app.briefly.catalog.domain.ReviewCandidates;
import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.application.port.SalesPageReader;
import app.briefly.catalog.application.port.ReviewSuggesterAi;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.error.NotFoundException;

/** 후기 후보는 판매 페이지 글에 그대로 있는 문장만 남긴다. 사용 확인·저장은 별도다. */
public class ReviewFinder {
    private final ProductStore products;
    private final SalesPageReader pages;
    private final ReviewSuggesterAi ai;
    private final AiUsageStore usage;
    public ReviewFinder(ProductStore products, SalesPageReader pages, ReviewSuggesterAi ai, AiUsageStore usage) {
        this.products = products; this.pages = pages; this.ai = ai; this.usage = usage;
    }
    public record ReviewSuggestion(String quote, String sourceUrl) { }
    public List<ReviewSuggestion> find(UserId user, UUID productId) {
        var product = products.find(user, productId).orElseThrow(() -> new NotFoundException("제품"));
        if (product.salesUrl() == null || product.salesUrl().isBlank()) return List.of();
        var page = pages.readReviews(product.salesUrl());
        if (!page.ok()) return List.of();
        try {
            var reply = ai.suggest(page.text());
            usage.record(user, null, null, productId, reply.usages(), Outcome.SUCCEEDED);
            return verified(reply.quotes(), page.text(), product.salesUrl());
        } catch (ReviewSuggesterAi.Failed e) {
            usage.record(user, null, null, productId, e.usages(), Outcome.FAILED);
            return List.of();
        }
    }
    public static List<ReviewSuggestion> verified(List<String> quotes, String page, String sourceUrl) {
        return ReviewCandidates.verified(quotes, page).quotes().stream()
                .map(q -> new ReviewSuggestion(q, sourceUrl)).toList();
    }
}
