package app.briefly.catalog.domain;

import static org.assertj.core.api.Assertions.*;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** 후기 원문·글자 수·순서·중복·후보 수 경계를 확인한다. */
class ReviewCandidatesTest {
    @Test void quotesMustBeVerbatimAndAtMost120Characters() {
        String quote = "가".repeat(120);
        var found = ReviewCandidates.verified(java.util.Arrays.asList(null, "", " ", "쓰기편해요", "쓰기 편해요", quote, quote + "가"),
                "쓰기 편해요 " + quote + "가");
        assertThat(found.quotes()).containsExactly("쓰기 편해요", quote);
        assertThatThrownBy(() -> found.quotes().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    @Test void keepsFirstEightDistinctQuotesInOriginalOrder() {
        var quotes = IntStream.range(0, 10).mapToObj(n -> "후기" + n).toList();
        var repeated = new java.util.ArrayList<>(quotes); repeated.addFirst("후기0");
        assertThat(ReviewCandidates.verified(repeated, String.join(" ", quotes)).quotes()).containsExactlyElementsOf(quotes.subList(0, 8));
        assertThat(ReviewCandidates.verified(null, "글").quotes()).isEmpty();
        assertThat(ReviewCandidates.verified(quotes, null).quotes()).isEmpty();
    }
}
