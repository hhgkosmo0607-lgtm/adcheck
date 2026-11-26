package app.briefly.ad.domain.context;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** 사실과 분리해 광고 분위기·표현에 참고하는 재료. */
public record AdMaterial(String text, Source source, String quote) {
	public enum Source { PAGE, PHOTO }

	/** 사실과 겹치는 내용·빈 값·긴 문장을 빼고 최대 8개만 보관한다. */
	public static List<AdMaterial> select(List<AdMaterial> candidates, List<AdFact> facts) {
		var seen = new HashSet<String>();
		facts.forEach(f -> seen.add(key(f.content())));
		var selected = new ArrayList<AdMaterial>();
		if (candidates != null) for (var material : candidates) {
			if (material == null || material.text() == null || material.source() == null) continue;
			String text = material.text().strip();
			if (text.isEmpty() || text.codePointCount(0, text.length()) > 60 || !seen.add(key(text))) continue;
			selected.add(new AdMaterial(text, material.source(), material.quote()));
			if (selected.size() == 8) break;
		}
		return List.copyOf(selected);
	}

	private static String key(String text) {
		return text.replaceAll("[\\s\\u00a0]+", "").toLowerCase(Locale.ROOT);
	}
}
