package app.briefly.catalog.application;

import java.util.List;
import java.util.UUID;
import app.briefly.catalog.application.port.ProductStore;
import app.briefly.catalog.application.port.SalesPageReader;
import app.briefly.catalog.application.port.SpecSuggesterAi;
import app.briefly.catalog.domain.SpecCandidates;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.ProductSpecs;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.error.NotFoundException;

/** 표부터 찾고, 후보 저장은 사용자에게 맡긴다. */
public class SpecFinder {
    private final ProductStore products;
    private final SalesPageReader pages;
    private final SpecSuggesterAi ai;
    private final AiUsageStore usage;
    public SpecFinder(ProductStore products, SalesPageReader pages, SpecSuggesterAi ai, AiUsageStore usage) {
        this.products = products; this.pages = pages; this.ai = ai; this.usage = usage;
    }
    /** lines: 후보 전부 (추천 6줄이 앞, 너무 긴 줄은 tooLong). source: table·ai·none */
    public record SpecSuggestions(List<SpecCandidates.SpecCandidate> lines, String source) { }
    public SpecSuggestions find(UserId user, UUID id) {
        var product = products.find(user, id).orElseThrow(() -> new NotFoundException("제품"));
        if (product.salesUrl() == null || product.salesUrl().isBlank()) return new SpecSuggestions(List.of(), "none");
        var page = pages.read(product.salesUrl());
        if (!page.ok()) return new SpecSuggestions(List.of(), "none");
        if (!page.specs().isEmpty()) return new SpecSuggestions(SpecCandidates.all(page.specs()), "table");
        try {
            var reply = ai.suggest(page.text());
            usage.record(user, null, null, id, reply.usages(), Outcome.SUCCEEDED);
            var verified = reply.lines() == null ? List.<ProductSpecs.SpecLine>of() : reply.lines().stream()
                    .filter(l -> SpecCandidates.appearsTogether(l, page.text())).toList();
            var candidates = SpecCandidates.all(verified);
            return new SpecSuggestions(candidates, candidates.isEmpty() ? "none" : "ai");
        } catch (SpecSuggesterAi.Failed e) {
            usage.record(user, null, null, id, e.usages(), Outcome.FAILED);
            return new SpecSuggestions(List.of(), "none");
        }
    }
}
