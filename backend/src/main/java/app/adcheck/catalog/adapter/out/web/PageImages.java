package app.adcheck.catalog.adapter.out.web;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.web.util.HtmlUtils;

/** 대표 이미지와 상품 사진 주소를 순서대로 모은다. */
final class PageImages {
	private PageImages() {
	}

	static final int MAX_CANDIDATES = 24;

	private static final Pattern IMG_TAG = Pattern.compile("<img\\b[^>]*>", Pattern.CASE_INSENSITIVE);
	private static final Pattern ATTR = Pattern.compile(
			"\\b(src|data-src|data-original|data-lazy-src|data-zoom-image|srcset|data-srcset)\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
	private static final Pattern META_IMG = Pattern.compile(
			"<meta[^>]+(?:property|name)=[\"'](?:og:image|og:image:secure_url|twitter:image)[\"'][^>]*content=[\"']([^\"']+)[\"']",
			Pattern.CASE_INSENSITIVE);
	/** 상품 사진이 아닌 것으로 보이는 이름 */
	private static final Pattern NOT_PRODUCT = Pattern.compile(
			"(logo|icon|sprite|banner|btn|button|blank|pixel|spacer|loading|placeholder|avatar|badge|arrow|star|rating|payment|kakao|naver|facebook|instagram|twitter|favicon|\\.svg|\\.gif|data:)",
			Pattern.CASE_INSENSITIVE);

	/** HTML에서 사진 주소를 모은다. 대표 이미지(og:image)를 앞에, 상대 주소는 페이지 주소 기준으로 풀고, 중복은 뺀다. */
	static List<String> extractImageUrls(String html, URI base) {
		var out = new LinkedHashSet<String>();
		Matcher m = META_IMG.matcher(html);
		while (m.find()) add(out, base, m.group(1));
		for (String u : PageText.jsonStrings(html, true)) add(out, base, u);
		Matcher tag = IMG_TAG.matcher(html);
		while (tag.find()) {
			Matcher a = ATTR.matcher(tag.group());
			while (a.find()) {
				String v = HtmlUtils.htmlUnescape(a.group(2));
				if (a.group(1).toLowerCase(Locale.ROOT).endsWith("srcset")) {
					// "주소 1x, 주소 2x" 중 마지막(보통 가장 큰 것)
					String[] parts = v.split(",");
					v = parts[parts.length - 1].strip().split("\\s+")[0];
				}
				add(out, base, v);
			}
		}
		return out.stream().limit(MAX_CANDIDATES).toList();
	}

	private static void add(LinkedHashSet<String> out, URI base, String raw) {
		String v = HtmlUtils.htmlUnescape(raw).strip();
		if (v.isEmpty() || NOT_PRODUCT.matcher(v).find()) return;
		try {
			URI u = base.resolve(v.startsWith("//") ? base.getScheme() + ":" + v : v);
			if (u.getScheme() == null || !u.getScheme().startsWith("http")) return;
			out.add(u.toString());
		} catch (IllegalArgumentException e) {
			// 깨진 주소는 건너뛴다
		}
	}
}
