package app.briefly.catalog.adapter.out.web;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.util.HtmlUtils;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** HTML·페이지 안 JSON에서 설명 글과 문자열을 뽑는다. */
final class PageText {
	private PageText() {
	}

	static final int MAX_TEXT = 12_000;

	private static final Pattern CHARSET = Pattern.compile("charset=[\"']?([\\w-]+)", Pattern.CASE_INSENSITIVE);

	static Charset charset(String contentType, byte[] body) {
		Matcher m = CHARSET.matcher(contentType);
		if (!m.find()) m = CHARSET.matcher(new String(body, 0, Math.min(body.length, 4096), StandardCharsets.ISO_8859_1));
		if (m.find(0)) {
			try {
				return Charset.forName(m.group(1));
			} catch (RuntimeException e) {
				// 모르는 이름이면 UTF-8
			}
		}
		return StandardCharsets.UTF_8;
	}

	private static final Pattern META = Pattern.compile(
			"<meta[^>]+(?:property|name)=[\"'](?:og:title|og:description|description)[\"'][^>]*content=[\"']([^\"']*)[\"']",
			Pattern.CASE_INSENSITIVE);

	/** HTML → 읽을 글. 제목·설명 메타 + 본문 글. 줄 단위로 겹치는 것은 뺀다. */
	static String toText(String html) {
		var lines = new LinkedHashSet<String>();
		Matcher meta = META.matcher(html);
		while (meta.find()) lines.add(HtmlUtils.htmlUnescape(meta.group(1)).strip());
		String body = html.replaceAll("(?is)<(script|style|noscript|svg|template)[^>]*>.*?</\\1>", " ")
				.replaceAll("(?is)<!--.*?-->", " ")
				.replaceAll("(?i)<br\\s*/?>|</(p|li|div|h[1-6]|tr|td|th|dd|dt|section|article)>", "\n")
				.replaceAll("(?s)<[^>]+>", " ");
		for (String line : HtmlUtils.htmlUnescape(body).split("\n")) {
			String t = line.replaceAll("[\\s\\u00a0]+", " ").strip();
			if (t.length() >= 2) lines.add(t);
		}
		// Next.js 같은 쇼핑몰은 소재·사이즈 설명을 HTML 글이 아니라 페이지 안 JSON에 둔다
		for (String line : jsonStrings(html, false)) lines.add(line);
		String text = String.join("\n", lines);
		return text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
	}

	private static final Pattern JSON_SCRIPT = Pattern.compile(
			"<script[^>]*(?:id=[\"']__NEXT_DATA__[\"']|type=[\"']application/ld\\+json[\"'])[^>]*>(.*?)</script>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final Pattern IMAGE_URL = Pattern.compile("^(?:https?:)?//[^\\s\"']+\\.(?:jpe?g|png|webp)(?:\\?[^\\s\"']*)?$|^https?://[^\\s\"']+\\.(?:jpe?g|png|webp)(?:\\?[^\\s\"']*)?$", Pattern.CASE_INSENSITIVE);

	/**
	 * 페이지 안 JSON(__NEXT_DATA__, ld+json)의 문자열 값을 모은다.
	 * @param images true면 사진 주소(.jpg·.png·.webp)만, false면 상품 설명으로 보이는 글만(주소·코드·짧은 값 제외)
	 */
	static List<String> jsonStrings(String html, boolean images) {
		var out = new LinkedHashSet<String>();
		Matcher m = JSON_SCRIPT.matcher(html);
		while (m.find()) {
			try {
				collect(JSON.readTree(m.group(1)), images, out, 0);
			} catch (RuntimeException e) {
				// 깨진 JSON은 건너뛴다
			}
			if (out.size() > 400) break;
		}
		return out.stream().limit(images ? 60 : 120).toList();
	}

	private static void collect(JsonNode n, boolean images, LinkedHashSet<String> out, int depth) {
		if (n == null || depth > 14 || out.size() > 400) return;
		if (n.isString()) {
			String v = n.asString().strip();
			if (images ? IMAGE_URL.matcher(v).matches() : looksLikeDescription(v)) out.add(images ? v : v.replaceAll("[ \\t]+", " "));
		} else if (n.isArray() || n.isObject()) {
			n.forEach(c -> collect(c, images, out, depth + 1));
		}
	}

	/** 상품 설명 글로 보이는 값: 한글이 있거나 소재·수치 표기가 있고, 주소·코드·HTML이 아닌 것 */
	static boolean looksLikeDescription(String v) {
		if (v.length() < 6 || v.length() > 500 || v.startsWith("http") || v.startsWith("//") || v.contains("<") || v.contains("{")) return false;
		boolean hangul = v.chars().anyMatch(c -> c >= 0xAC00 && c <= 0xD7A3);
		boolean spec = v.matches("(?s).*(\\d+\\s?(cm|mm|kg|g|ml|%)|cotton|polyester|nylon|wool|linen|leather|cashmere|size|SIZE).*");
		return (hangul || spec) && !v.matches("^[A-Za-z0-9_\\-:/.]+$");
	}
}
