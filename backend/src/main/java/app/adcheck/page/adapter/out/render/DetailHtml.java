package app.adcheck.page.adapter.out.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.web.util.HtmlUtils;

import app.adcheck.page.application.port.PagePainter.Sheet;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.Section;

/**
 * 상세페이지 HTML. 맨 위 머리(대표 사진·브랜드·제목)와 구역마다 section 하나씩을 만든다.
 * 렌더러는 section 경계에서만 이미지를 자른다.
 */
final class DetailHtml {

	static final String ORIGIN = "https://page.adcheck.local";
	private static final String NEUTRAL = "#26262b";

	private DetailHtml() {
	}

	static String build(String css, Sheet sheet) {
		var out = new StringBuilder("<!doctype html><html lang=\"ko\"><head><meta charset=\"utf-8\"><style>")
				.append(css.replace("{{fontUrl}}", ORIGIN + "/font.woff2"))
				.append(":root{").append(colors(sheet.color())).append("}</style></head><body>");
		List<Section> sections = sheet.draft().sections();
		boolean heroFirst = !sections.isEmpty() && sections.getFirst().kind().opensPage();
		// 머리: 첫 구역이 대표 구역이면 그 사진과 글을 제목과 함께 놓는다
		out.append("<section class=\"head\">");
		if (heroFirst) photo(out, sheet, sections.getFirst());
		out.append("<div class=\"inner\">");
		if (sheet.brand() != null && !sheet.brand().isBlank()) out.append(div("brand", sheet.brand()));
		out.append(div("title", sheet.draft().title())).append("<div class=\"rule\"></div>");
		if (heroFirst) {
			var lead = new ArrayList<Block>();
			if (sections.getFirst().heading() != null) lead.add(Block.text(sections.getFirst().heading()));
			lead.addAll(sections.getFirst().blocks());
			blocks(out, lead);
		}
		out.append("</div></section>");
		int point = 0;
		for (int i = heroFirst ? 1 : 0; i < sections.size(); i++) {
			Section section = sections.get(i);
			boolean feature = section.kind().takesPhoto() && !section.kind().opensPage();
			String name = section.kind().name().toLowerCase(Locale.ROOT);
			out.append("<section class=\"").append(name).append(i % 2 == 0 ? "" : " tint").append("\">");
			photo(out, sheet, section);
			out.append("<div class=\"inner\">");
			if (feature) out.append(div("label", "POINT %02d".formatted(++point)));
			if (section.heading() != null) out.append(div("heading", section.heading()));
			blocks(out, section.blocks());
			out.append("</div></section>");
		}
		return out.append("</body></html>").toString();
	}

	static String photoUrl(Section section) {
		return ORIGIN + "/photo/" + section.photoId();
	}

	private static void photo(StringBuilder out, Sheet sheet, Section section) {
		if (section.photoId() == null || !sheet.photos().containsKey(section.photoId())) return;
		out.append("<img class=\"photo\" src=\"").append(photoUrl(section)).append("\" alt=\"\">");
	}

	/** 이어진 목록 줄은 ul 하나로, 이어진 표 줄은 table 하나로 묶는다 */
	private static void blocks(StringBuilder out, List<Block> blocks) {
		if (blocks.isEmpty()) return;
		out.append("<div class=\"blocks\">");
		String open = null;
		for (Block block : blocks) {
			String group = block.type().bullet() ? "ul" : block.type().specRow() ? "table" : null;
			if (open != null && !open.equals(group)) out.append("</").append(open).append('>');
			if (group != null && !group.equals(open)) out.append(group.equals("ul") ? "<ul class=\"bullets\">" : "<table class=\"table\">");
			open = group;
			if (block.type().bullet()) out.append("<li>").append(escape(block.text())).append("</li>");
			else if (block.type().specRow()) out.append("<tr><th>").append(escape(block.label())).append("</th><td>").append(escape(block.value())).append("</td></tr>");
			else out.append(div(block.type().notice() ? "notice" : "text", block.text()));
		}
		if (open != null) out.append("</").append(open).append('>');
		out.append("</div>");
	}

	/**
	 * 브랜드 대표색에서 색 변수를 만든다. 대표색이 없거나 잘못된 값이면 중립색.
	 * 흰 바탕 위 강조 글자는 대표색이 너무 밝으면 진한 회색으로, 대표색 바탕 위 글자는 밝기에 따라 흰색·검정으로 고른다.
	 */
	static String colors(String color) {
		String accent = color != null && color.matches("#[0-9a-fA-F]{6}") ? color : NEUTRAL;
		double light = luminance(accent);
		boolean darkText = light > 0.45;
		// 흰색(밝기 1)과의 대비 3:1 미만이면 글자색으로 쓰지 않는다
		String accentText = 1.05 / (light + 0.05) >= 3 ? accent : NEUTRAL;
		return "--accent:" + accent + ";--accent-text:" + accentText + ";--on-accent:" + (darkText ? "#16161a" : "#ffffff")
				+ ";--on-accent-line:" + (darkText ? "rgba(0,0,0,.16)" : "rgba(255,255,255,.24)") + ";";
	}

	/** WCAG 상대 밝기 (0 검정 ~ 1 흰색) */
	private static double luminance(String hex) {
		double[] weights = { 0.2126, 0.7152, 0.0722 };
		double sum = 0;
		for (int i = 0; i < 3; i++) {
			double c = Integer.parseInt(hex.substring(1 + i * 2, 3 + i * 2), 16) / 255.0;
			sum += weights[i] * (c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
		}
		return sum;
	}

	private static String div(String cls, String text) {
		return "<div class=\"" + cls + "\">" + escape(text) + "</div>";
	}

	private static String escape(String text) {
		return HtmlUtils.htmlEscape(text == null ? "" : text);
	}
}
