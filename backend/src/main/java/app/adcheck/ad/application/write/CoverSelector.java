package app.adcheck.ad.application.write;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

import app.adcheck.ad.application.port.CopyAi;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.check.ComplianceRules;
import app.adcheck.ad.domain.check.CopyQuality;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.ad.domain.check.ReviewIssues;
import app.adcheck.ad.domain.check.StyleRules;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.write.CoverCandidate;

/** 표지 후보를 무료 검사 → 한 번의 사실·법규 검수 → 점수 순서로 고른다. */
final class CoverSelector {
    private final CopyAi ai;
    CoverSelector(CopyAi ai) { this.ai = ai; }

    CopyResult select(CopyResult copy, List<CoverCandidate> candidates, Brief brief, AdContext ctx, UsageLog usages) {
        if (!brief.template().writesCardCopy() || copy.cards().isEmpty()) return copy;
        try {
            var seen = new HashSet<String>();
            var eligible = candidates.stream().limit(8).filter(c -> c != null && c.eligible(ctx))
                    .sorted(Comparator.comparingInt(CoverCandidate::score).reversed())
                    .filter(c -> seen.add(c.title().strip()))
                    .filter(c -> CopyValidator.validate(c.apply(copy), brief, ctx).isEmpty())
                    .filter(c -> ComplianceRules.check(c.apply(copy), ctx, brief.genre()).isEmpty())
                    .filter(c -> !CopyQuality.repeatsCover(c.apply(copy)))
                    .filter(c -> StyleRules.check(new CopyResult(copy.template(), List.of(c.card(copy.cards().getFirst(), 1)), null, List.of())).isEmpty())
                    .toList();
            if (eligible.isEmpty()) return copy;
            var cards = new ArrayList<CardCopy>();
            for (int i = 0; i < eligible.size(); i++) cards.add(eligible.get(i).card(copy.cards().getFirst(), i + 1));
            var batch = new CopyResult(copy.template(), cards, null, List.of());
            var issues = usages.receive(() -> ai.reviewCovers(brief, ctx, batch)).stream()
                    .filter(p -> !ReviewIssues.notAProblem(p.ruleLabel(), p.reason())).toList();
            // 후보를 특정하지 못한 지적은 안전하게 전체 탈락으로 본다.
            if (issues.stream().anyMatch(p -> p.card() <= 0 || p.card() > eligible.size())) return copy;
            var passed = new ArrayList<CoverCandidate>();
            for (int i = 0; i < eligible.size(); i++) {
                int number = i + 1;
                if (issues.stream().noneMatch(p -> p.card() == number)) passed.add(eligible.get(i));
            }
            if (passed.isEmpty()) return copy;
            return passed.getFirst().apply(copy).withCoverOptions(passed.stream().skip(1).map(CoverCandidate::option).toList());
        } catch (RuntimeException e) {
            // 후보 선택에 실패하면 검사를 통과한 원래 표지를 쓴다.
            return copy;
        }
    }
}
