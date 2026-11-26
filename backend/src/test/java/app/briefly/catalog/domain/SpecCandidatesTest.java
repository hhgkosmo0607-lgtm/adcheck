package app.briefly.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import app.briefly.shared.domain.ProductSpecs;
import app.briefly.shared.domain.ProductSpecs.SpecLine;

/** 후보는 전부, 앞 6줄 추천, 긴 줄 표시, 같은 항목 한 번, 순서표에 없는 항목도 남는지 확인한다. */
class SpecCandidatesTest {
    @Test void keepsEveryLineAndRecommendsSixShortOnes() {
        var lines = new ArrayList<SpecLine>();
        for (int i = 0; i < 7; i++) lines.add(new SpecLine("기타" + i, "원문" + i));
        lines.add(new SpecLine("충전재", "덕다운 80%"));
        lines.add(new SpecLine("소재", "가".repeat(ProductSpecs.VALUE_MAX + 1)));
        lines.add(new SpecLine("무게", "320g"));
        lines.add(new SpecLine("무게", "중복"));
        lines.add(new SpecLine("", "빈 항목"));
        var all = SpecCandidates.all(lines);
        assertThat(all).hasSize(10);
        assertThat(all).extracting(SpecCandidates.SpecCandidate::label)
                .startsWith("소재", "충전재", "무게", "기타0");
        assertThat(all.getFirst().tooLong()).isTrue();
        assertThat(all.getFirst().recommended()).isFalse();
        assertThat(all.stream().filter(SpecCandidates.SpecCandidate::recommended).map(SpecCandidates.SpecCandidate::label))
                .containsExactly("충전재", "무게", "기타0", "기타1", "기타2", "기타3");
        assertThat(all).filteredOn(c -> c.label().equals("무게")).singleElement()
                .extracting(SpecCandidates.SpecCandidate::value).isEqualTo("320g");
    }

    @Test void capsVeryLongPagesAndHandlesNull() {
        var lines = new ArrayList<SpecLine>();
        for (int i = 0; i < 50; i++) lines.add(new SpecLine("항목" + i, "값"));
        assertThat(SpecCandidates.all(lines)).hasSize(SpecCandidates.MAX_CANDIDATES);
        assertThat(SpecCandidates.all(null)).isEqualTo(List.of());
    }
}
