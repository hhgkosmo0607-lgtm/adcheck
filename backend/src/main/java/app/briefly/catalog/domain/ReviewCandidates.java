package app.briefly.catalog.domain;

import java.util.List;

/** 판매 페이지 원문에서 확인한 후기 후보. 원문은 자르거나 다듬지 않는다. */
public record ReviewCandidates(List<String> quotes) {
    public ReviewCandidates {
        quotes = List.copyOf(quotes);
    }

    public static ReviewCandidates verified(List<String> quotes, String page) {
        if (quotes == null || page == null) return new ReviewCandidates(List.of());
        return new ReviewCandidates(quotes.stream()
                .filter(q -> q != null && !q.isBlank() && q.length() <= 120 && page.contains(q))
                .distinct().limit(8).toList());
    }
}
