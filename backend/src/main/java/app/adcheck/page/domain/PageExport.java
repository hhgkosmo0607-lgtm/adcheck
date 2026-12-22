package app.adcheck.page.domain;

import java.util.Locale;
import java.util.function.Function;

/**
 * 글 내보내기. 블로그는 마크다운과 붙여 넣기용 단순 HTML(h2·p·ul·strong), 상세페이지는 자사몰에 붙이는 한 덩어리 HTML(인라인 스타일).
 */
public final class PageExport {

	/** 내보내는 형식 */
	public enum Format {
		MD, HTML;

		public static Format read(String name) {
			try {
				return valueOf(String.valueOf(name).strip().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				return null;
			}
		}

		public String code() {
			return name().toLowerCase(Locale.ROOT);
		}

		/**
		 * @param photoUrl 구역 사진의 공개 주소 찾기 (없으면 null을 돌려준다)
		 */
		public String write(PageKind kind, PageDraft draft, String color, Function<Section, String> photoUrl) {
			if (this == MD) return kind.rendered() ? markdown(draft) : markdown(draft, photoUrl);
			return kind.rendered() ? detailHtml(draft, color, photoUrl) : blogHtml(draft, photoUrl);
		}
	}

	private static final String NEUTRAL = "#222222";

	private PageExport() {
	}

	public static String markdown(PageDraft draft) {
		return markdown(draft, s -> null);
	}

	private static String markdown(PageDraft draft, Function<Section, String> photoUrl) {
		var out = new StringBuilder("# ").append(draft.title()).append("\n");
		for (Section section : draft.sections()) {
			if (section.heading() != null) out.append("\n## ").append(section.heading()).append("\n");
			String url = photoUrl.apply(section);
			if (url != null) out.append("\n![제품 사진](").append(destination(url)).append(")\n");
			else if (section.stockPhoto() != null) {
				var photo = section.stockPhoto();
				out.append("\n[![참고 이미지](").append(destination(photo.imageUrl())).append(")](").append(destination(photo.photoPageUrl()))
						.append(")\n\n참고 이미지 · 사진: [").append(markdownName(photo.photographer())).append("](")
						.append(destination(photo.photographerUrl())).append(") / [Pexels](").append(StockPhoto.PEXELS_URL).append(")\n");
			}
			boolean inList = false;
			for (Block block : section.blocks()) {
				boolean item = block.type().bullet() || block.type().specRow();
				if (!item || !inList) out.append('\n');
				inList = item;
				if (block.type().bullet()) out.append("- ").append(block.text()).append('\n');
				else if (block.type().specRow()) out.append("- **").append(block.label()).append("**: ").append(block.value()).append('\n');
				else if (block.type().notice()) out.append("> ").append(block.text()).append('\n');
				else out.append(block.text()).append('\n');
			}
		}
		return out.toString();
	}

	public static String blogHtml(PageDraft draft) {
		return blogHtml(draft, s -> null);
	}

	private static String blogHtml(PageDraft draft, Function<Section, String> photoUrl) {
		var out = new StringBuilder("<h2>").append(escape(draft.title())).append("</h2>\n");
		for (Section section : draft.sections()) {
			if (section.heading() != null) out.append("<h2>").append(escape(section.heading())).append("</h2>\n");
			String url = photoUrl.apply(section);
			if (url != null) out.append("<img src=\"").append(escape(url)).append("\" alt=\"제품 사진\" style=\"max-width:100%;height:auto;\">\n");
			else if (section.stockPhoto() != null) {
				var photo = section.stockPhoto();
				out.append("<figure><a href=\"").append(escape(photo.photoPageUrl())).append("\"><img src=\"")
						.append(escape(photo.imageUrl())).append("\" alt=\"참고 이미지\" style=\"max-width:100%;height:auto;\"></a>")
						.append("<figcaption>참고 이미지 · 사진: <a href=\"").append(escape(photo.photographerUrl())).append("\">")
						.append(escape(photo.photographer())).append("</a> / <a href=\"").append(StockPhoto.PEXELS_URL)
						.append("\">Pexels</a></figcaption></figure>\n");
			}
			boolean inList = false;
			for (Block block : section.blocks()) {
				boolean item = block.type().bullet() || block.type().specRow();
				if (item && !inList) out.append("<ul>\n");
				if (!item && inList) out.append("</ul>\n");
				inList = item;
				if (block.type().bullet()) out.append("<li>").append(escape(block.text())).append("</li>\n");
				else if (block.type().specRow())
					out.append("<li><strong>").append(escape(block.label())).append("</strong> ").append(escape(block.value())).append("</li>\n");
				else if (block.type().notice()) out.append("<p><strong>").append(escape(block.text())).append("</strong></p>\n");
				else out.append("<p>").append(escape(block.text())).append("</p>\n");
			}
			if (inList) out.append("</ul>\n");
		}
		return out.toString();
	}

	/** 클래스·스타일시트 없이 인라인 스타일만 쓴다 (쇼핑몰 편집기가 style 태그를 지우는 경우가 많다) */
	public static String detailHtml(PageDraft draft, String color, Function<Section, String> photoUrl) {
		String accent = color == null || !color.matches("#[0-9a-fA-F]{6}") ? NEUTRAL : color;
		String body = "margin:0 0 14px;font-size:17px;line-height:1.75;color:#333;word-break:keep-all;overflow-wrap:anywhere;";
		var out = new StringBuilder("<div style=\"max-width:860px;margin:0 auto;font-family:Pretendard,'Apple SD Gothic Neo','Malgun Gothic',sans-serif;color:#222;\">\n");
		boolean first = true;
		for (Section section : draft.sections()) {
			String url = photoUrl.apply(section);
			if (url != null) out.append("<img src=\"").append(escape(url)).append("\" alt=\"").append(escape(draft.title()))
					.append("\" style=\"display:block;width:100%;height:auto;\">\n");
			out.append("<div style=\"padding:48px 40px;\">\n");
			if (first) out.append("<h1 style=\"margin:0 0 20px;font-size:34px;line-height:1.3;word-break:keep-all;\">")
					.append(escape(draft.title())).append("</h1>\n");
			first = false;
			if (section.heading() != null) out.append("<h2 style=\"margin:0 0 20px;font-size:26px;line-height:1.35;color:").append(accent)
					.append(";word-break:keep-all;\">").append(escape(section.heading())).append("</h2>\n");
			boolean inTable = false;
			for (Block block : section.blocks()) {
				if (block.type().specRow() && !inTable) out.append("<table style=\"width:100%;border-collapse:collapse;border-top:2px solid ").append(accent).append(";\">\n");
				if (!block.type().specRow() && inTable) out.append("</table>\n");
				inTable = block.type().specRow();
				if (inTable) out.append("<tr><th style=\"width:28%;padding:14px 12px;text-align:left;font-size:16px;background:#f6f6f6;border-bottom:1px solid #e5e5e5;\">")
						.append(escape(block.label())).append("</th><td style=\"padding:14px 12px;font-size:16px;border-bottom:1px solid #e5e5e5;overflow-wrap:anywhere;\">")
						.append(link(block.value())).append("</td></tr>\n");
				else if (block.type().bullet()) out.append("<p style=\"").append(body).append("padding-left:18px;text-indent:-18px;\">• ").append(escape(block.text())).append("</p>\n");
				else if (block.type().notice()) out.append("<p style=\"").append(body).append("padding:14px 16px;background:#f6f6f6;font-size:15px;color:#555;\">").append(escape(block.text())).append("</p>\n");
				else out.append("<p style=\"").append(body).append("\">").append(escape(block.text())).append("</p>\n");
			}
			if (inTable) out.append("</table>\n");
			out.append("</div>\n");
		}
		return out.append("</div>\n").toString();
	}

	private static String markdownName(String name) {
		return escape(name).replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]")
				.replace("*", "\\*").replace("_", "\\_").replace("`", "\\`");
	}

	private static String destination(String url) {
		return url.replace("(", "%28").replace(")", "%29").replace(" ", "%20").replace("<", "%3C").replace(">", "%3E");
	}

	private static String link(String value) {
		String safe = escape(value);
		return value.matches("https?://\\S+") ? "<a href=\"" + safe + "\" style=\"color:inherit;\">" + safe + "</a>" : safe;
	}

	public static String escape(String text) {
		return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}
}
