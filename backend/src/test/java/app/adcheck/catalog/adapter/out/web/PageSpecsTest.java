package app.adcheck.catalog.adapter.out.web;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;

/** 구조가 있는 쌍을 원문 그대로 전부 읽는지 확인한다 (고르기는 SpecCandidatesTest). */
class PageSpecsTest {
    @Test void tableAndDefinitionsAndPairsKeepOriginalValues() {
        var specs = PageSpecs.extract("<table><tr><th>소재</th><td>면 100%</td></tr></table><dl><dt>크기</dt><dd>20 &times; 30cm</dd></dl><p>관리: 손세탁</p>");
        assertThat(specs).extracting(l -> l.value()).containsExactly("면 100%", "20 × 30cm", "손세탁");
    }
    @Test void doesNotTruncateOrReadScriptsAndKeepsEveryLine() {
        String html = "<script><p>비밀: 값</p></script><p>내용: " + "가".repeat(41) + "</p>";
        for (int i = 0; i < 7; i++) html += "<p>기타" + i + ": 원문" + i + "</p>";
        var lines = PageSpecs.extract(html);
        assertThat(lines).hasSize(8).extracting(l -> l.label()).doesNotContain("비밀");
        assertThat(lines.getFirst().value()).hasSize(41);
    }
    @Test void emptyAndUnpairedTablesReturnNoCandidates() {
        assertThat(PageSpecs.extract("<p>환영합니다</p><table><tr><td>하나</td><td>둘</td><td>셋</td></tr></table>")).isEmpty();
    }
}
