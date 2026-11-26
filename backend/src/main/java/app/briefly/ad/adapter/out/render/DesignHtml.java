package app.briefly.ad.adapter.out.render;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import app.briefly.ad.domain.render.LayoutSpec;

/**
 * AI가 짠 카드 디자인을 그릴 페이지로 감싼다. 글자는 렌더러가 나중에 채우므로 여기서는 틀만 만든다.
 * AI가 쓴 HTML·CSS는 믿지 않는다: 스크립트·이벤트 속성·외부 주소를 지우고, CSP로 한 번 더 막는다
 * (외부 요청은 렌더러가 가로채서 끊는다).
 */
final class DesignHtml {

	private DesignHtml() {
	}

	private static final Pattern SCRIPT = Pattern.compile("(?is)<script\\b.*?(</script\\s*>|$)");
	private static final Pattern BANNED_TAG = Pattern.compile(
			"(?i)</?(iframe|object|embed|link|meta|base|form|input|button|textarea|select|video|audio|source|frame|frameset|html|head|body|title|!doctype)\\b[^>]*>");
	private static final Pattern EVENT_ATTR = Pattern.compile("(?i)\\s+on[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)");
	private static final Pattern JS_URL = Pattern.compile("(?i)javascript:");
	private static final Pattern IMPORT = Pattern.compile("(?i)@import[^;]*;?");
	private static final Pattern STYLE_CLOSE = Pattern.compile("(?i)</\\s*style");
	/** 카드 번호 클래스는 #canvas 자체에 붙는데 AI가 "#canvas .card-3"처럼 띄어 쓰면 아무 데도 안 맞는다 → 붙여 준다 */
	private static final Pattern CARD_SELECTOR = Pattern.compile("#canvas\\s+\\.(card-\\d+)\\b");

	static String cleanHtml(String html) {
		if (html == null) return "";
		String s = SCRIPT.matcher(html).replaceAll("");
		s = BANNED_TAG.matcher(s).replaceAll("");
		s = EVENT_ATTR.matcher(s).replaceAll("");
		return JS_URL.matcher(s).replaceAll("");
	}

	static String cleanCss(String css) {
		if (css == null) return "";
		String s = IMPORT.matcher(css).replaceAll("");
		s = STYLE_CLOSE.matcher(s).replaceAll("");
		s = s.replace("expression(", "");
		s = CARD_SELECTOR.matcher(s).replaceAll("#canvas.$1");
		return JS_URL.matcher(s).replaceAll("");
	}

	/**
	 * @param vars 캔버스에 걸 CSS 변수 (예: --photo: url(...)). AI CSS가 배경 사진으로 쓸 수 있다
	 */
	static String page(String css, String cardHtml, String canvasClass, String vars) {
		String origin = CardHtml.ORIGIN;
		return "<!doctype html><html lang=\"ko\"><head><meta charset=\"utf-8\">"
				+ "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src " + origin
				+ "; font-src " + origin + "; style-src 'unsafe-inline'\">"
				+ "<style>@font-face{font-family:\"Pretendard\";src:url(\"" + origin
				+ "/font.woff2\") format(\"woff2\");font-weight:100 900;font-display:block;}" + moodFonts(origin)
				+ "*{box-sizing:border-box;}html,body{margin:0;padding:0;width:" + LayoutSpec.WIDTH + "px;height:"
				+ LayoutSpec.HEIGHT + "px;overflow:hidden;background:#fff;}"
				+ "#canvas{position:relative;width:" + LayoutSpec.WIDTH + "px;height:" + LayoutSpec.HEIGHT
				+ "px;overflow:hidden;font-family:\"Pretendard\",sans-serif;word-break:keep-all;overflow-wrap:anywhere;"
				+ "-webkit-font-smoothing:antialiased;}</style>"
				+ "<style>" + cleanCss(css) + "</style></head><body>"
				+ "<div id=\"canvas\" class=\"" + canvasClass + "\" style=\"" + vars + "\">" + cleanHtml(cardHtml)
				+ "</div></body></html>";
	}

	/** 분위기 제목 글꼴 (card.css와 같은 파일). 쓰지 않으면 읽지 않는다 */
	private static final List<String[]> MOOD_FONTS = List.of(
			new String[] { "Noto Serif KR", "NotoSerifKR-Medium", "500" },
			new String[] { "Black Han Sans", "BlackHanSans-Regular", "400" },
			new String[] { "Jua", "Jua-Regular", "400" },
			new String[] { "Gowun Batang", "GowunBatang-Regular", "400" });

	static String moodFonts(String origin) {
		var s = new StringBuilder();
		for (String[] f : MOOD_FONTS) s.append("@font-face{font-family:\"").append(f[0]).append("\";src:url(\"").append(origin)
				.append("/fonts/").append(f[1]).append(".woff2\") format(\"woff2\");font-weight:").append(f[2]).append(";font-display:block;}");
		return s.toString();
	}

	/** 문장·채울 자리·사진을 넣고 글꼴·사진이 다 읽힐 때까지 기다린다. 넣을 수 없는 자리가 있으면 문제 목록으로 돌려준다. */
	static final String FILL = script("design-fill.js");

	/**
	 * 검사: 필요한 문장이 다 있는지, AI가 직접 쓴 글자가 없는지(CSS content 포함), 글이 카드 안에서 잘리지 않고
	 * 읽을 만한 크기로 보이는지, 바탕과 색 차이가 충분한지, 글끼리 겹치지 않는지, 화면 캡처 위에 글이 올라가지 않는지.
	 */
	static final String CHECK = script("design-check.js");

	/** 클래스 초기화 때 한 번만 읽는다. 자원이 빠졌으면 바로 실패한다. */
	private static String script(String name) {
		try (var in = DesignHtml.class.getResourceAsStream("/render/" + name)) {
			if (in == null) throw new IllegalStateException("렌더링 스크립트가 없습니다: " + name);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException("렌더링 스크립트를 읽지 못했습니다: " + name, e);
		}
	}
}
