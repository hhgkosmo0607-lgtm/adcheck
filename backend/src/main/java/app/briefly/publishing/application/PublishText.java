package app.briefly.publishing.application;

import java.util.ArrayList;
import java.util.List;

import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.TemplateType;
import app.briefly.publishing.domain.IgAccount;

public final class PublishText {
	private PublishText() {}
	static final String AD_LABEL = "광고";
	/** 이미지 순서대로 카드의 칸 문장을 잇는다. 없는 카드와 글 없는 사진은 빈 값으로 둔다. */
	public static List<String> altTexts(Content content) {
		var cards = content.copy().cards();
		return java.util.stream.IntStream.range(0, content.cardPaths().size()).mapToObj(i -> {
			if (i >= cards.size()) return "";
			String text = cards.get(i).slots().stream()
					.map(slot -> slot.text() == null ? "" : slot.text().replaceAll("\\R", " ").strip())
					.filter(value -> !value.isBlank())
					.collect(java.util.stream.Collectors.joining(" "));
			return text.codePointCount(0, text.length()) > 1000
					? text.substring(0, text.offsetByCodePoints(0, 999)) + "…" : text;
		}).toList();
	}

	/** 캡션 + 해시태그. 홍보·협찬 계정이면 첫 줄에 광고 표시를 강제로 넣는다. 2,200자를 넘으면 해시태그부터 줄인다. */
	public static String caption(Content content, IgAccount.Nature nature) {
		String body = content.copy().caption() == null ? "" : content.copy().caption().strip();
		if (nature == IgAccount.Nature.PROMOTION && !body.startsWith(AD_LABEL)) {
			body = AD_LABEL + "\n" + body;
		}
		List<String> tags = new ArrayList<>(content.copy().hashtags().stream()
				.limit(TemplateType.HASHTAG_MAX).toList());
		String out;
		while (true) {
			out = tags.isEmpty() ? body : body + "\n\n" + String.join(" ", tags);
			if (out.codePointCount(0, out.length()) <= TemplateType.CAPTION_MAX || tags.isEmpty()) break;
			tags.removeLast();
		}
		return out;
	}
}
