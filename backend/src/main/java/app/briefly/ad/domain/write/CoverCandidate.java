package app.briefly.ad.domain.write;

import java.util.ArrayList;
import java.util.List;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.CoverOption;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.context.AdContext;

/** 네 기준을 같은 비중으로 더한다. 점수와 근거가 온전한 후보만 고른다. */
public record CoverCandidate(CoverHook hook, String title, String subtitle, List<String> factIds,
        int stopping, int specificity, int truth, int relevance) {
    public CoverCandidate { factIds = factIds == null ? List.of() : List.copyOf(factIds); }
    public int score() { return stopping + specificity + truth + relevance; }
    public boolean eligible(AdContext ctx) {
        return hook != null && title != null && !title.isBlank() && subtitle != null
                && List.of(stopping, specificity, truth, relevance).stream().allMatch(n -> n >= 0 && n <= 10)
                && truth > 0 && !factIds.isEmpty()
                && factIds.stream().allMatch(id -> ctx.fact(id).map(f -> f.hasEvidence()).orElse(false));
    }
    public CoverOption option() { return new CoverOption(hook.name(), title.strip(), subtitle.strip(), factIds); }
    public CardCopy card(CardCopy original, int index) {
        return new CardCopy(index, original.role(), original.photoKind(), List.of(
                new SlotCopy("title", title.strip(), factIds, false),
                new SlotCopy("subtitle", subtitle.strip(), factIds, false)));
    }
    public CopyResult apply(CopyResult copy) {
        var cards = new ArrayList<>(copy.cards());
        cards.set(0, card(cards.getFirst(), 1));
        return copy.withCards(cards);
    }
}
