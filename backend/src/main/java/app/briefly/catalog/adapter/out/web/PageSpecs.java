package app.briefly.catalog.adapter.out.web;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;
import app.briefly.shared.domain.ProductSpecs.SpecLine;

/** 표·정의 목록·콜론으로 나눈 항목과 값을 원문 그대로 읽는다. */
final class PageSpecs {
    private PageSpecs() { }
    static List<SpecLine> extract(String html) {
        var lines = new ArrayList<SpecLine>();
        String clean = html.replaceAll("(?is)<(script|style|noscript)[^>]*>.*?</\\1>", "");
        var rows = Pattern.compile("(?is)<tr\\b[^>]*>(.*?)</tr>").matcher(clean);
        while (rows.find()) {
            var cells = Pattern.compile("(?is)<t[hd]\\b[^>]*>(.*?)</t[hd]>").matcher(rows.group(1));
            var values = new ArrayList<String>();
            while (cells.find()) values.add(text(cells.group(1)));
            if (values.size() == 2) lines.add(new SpecLine(values.get(0), values.get(1)));
        }
        var dl = Pattern.compile("(?is)<dt\\b[^>]*>(.*?)</dt>\\s*<dd\\b[^>]*>(.*?)</dd>").matcher(clean);
        while (dl.find()) lines.add(new SpecLine(text(dl.group(1)), text(dl.group(2))));
        for (String line : PageText.toText(clean).split("\\n")) {
            String[] pair = line.split("[:：]", 2);
            if (pair.length == 2) lines.add(new SpecLine(pair[0], pair[1]));
        }
        return lines.stream().filter(l -> !l.label().isEmpty() && !l.value().isEmpty()).toList();
    }
    private static String text(String html) {
        return HtmlUtils.htmlUnescape(html.replaceAll("(?s)<[^>]*>", " ")).replaceAll("[\\s\\u00a0]+", " ").strip();
    }
}
