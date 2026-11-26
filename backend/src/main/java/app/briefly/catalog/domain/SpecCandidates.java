package app.briefly.catalog.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

import app.briefly.shared.domain.ProductSpecs.SpecLine;
import app.briefly.shared.domain.ProductSpecs;

/**
 * 판매 페이지에서 읽은 상세 정보 후보. 원문을 줄이지 않고 전부 보여 주되, 짧은 실물 정보부터 앞에 두고
 * 카드에 바로 넣을 수 있는 위 6줄을 추천한다. 같은 항목은 한 번만 쓴다. 너무 긴 줄도 보여 주고 줄여 달라고 표시한다.
 */
public final class SpecCandidates {
    private SpecCandidates() { }
    /** 화면에 보여 줄 후보 상한 (페이지 하나에서 읽는 표 줄이 이보다 많은 일은 드물다) */
    public static final int MAX_CANDIDATES = 30;
    private static final List<String> PRIORITY = List.of("소재", "재질", "충전재", "용량", "무게", "크기", "치수", "색상", "구성", "제조국", "제조자", "관리", "취급");

    /** 후보 한 줄. recommended면 화면이 미리 고른다. tooLong이면 카드 칸보다 길어 줄여야 넣을 수 있다. */
    public record SpecCandidate(String label, String value, boolean recommended, boolean tooLong) { }

    private static int priority(SpecLine line) {
        for (int i = 0; i < PRIORITY.size(); i++) if (line.label().contains(PRIORITY.get(i))) return i;
        return PRIORITY.size();
    }
    private static boolean tooLong(SpecLine l) {
        return l.label().codePointCount(0, l.label().length()) > ProductSpecs.LABEL_MAX
                || l.value().codePointCount(0, l.value().length()) > ProductSpecs.VALUE_MAX;
    }
    public static boolean appearsTogether(SpecLine line, String page) {
        if (line == null || line.label().isBlank() || line.value().isBlank()) return false;
        return java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(line.label()) + "\\s*[:：]?\\s*"
                + java.util.regex.Pattern.quote(line.value())).matcher(page).find();
    }
    /** 빈 값·같은 항목만 빼고 전부. 같은 우선순위는 원문 순서, 카드에 들어가는 줄 중 앞의 6줄이 추천 */
    public static List<SpecCandidate> all(List<SpecLine> lines) {
        if (lines == null) return List.of();
        var labels = new HashSet<String>();
        var kept = lines.stream().filter(l -> l != null && !l.label().isBlank() && !l.value().isBlank())
                .sorted(Comparator.comparingInt(SpecCandidates::priority))
                .filter(l -> labels.add(l.label())).limit(MAX_CANDIDATES).toList();
        var out = new ArrayList<SpecCandidate>();
        int recommended = 0;
        for (var l : kept) {
            boolean longLine = tooLong(l);
            boolean pick = !longLine && recommended < ProductSpecs.MAX_LINES;
            if (pick) recommended++;
            out.add(new SpecCandidate(l.label(), l.value(), pick, longLine));
        }
        return List.copyOf(out);
    }
}
