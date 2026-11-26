package app.briefly.ad.adapter.out.render;

import java.util.Locale;

import org.springframework.web.util.HtmlUtils;

import app.briefly.ad.domain.render.LayoutSpec;
import app.briefly.ad.domain.render.Palette;

/**
 * 기본 틀 카드 HTML의 공통 조립: 문서 머리(card.css, 색·배치 규격 CSS 변수)와 이스케이프한 글 칸.
 * 배치 규격 숫자는 {@link LayoutSpec}에서 CSS 변수로 옮겨, card.css는 숫자 대신 변수를 읽는다.
 */
final class CardPage {
	/** {@link LayoutSpec}을 옮긴 CSS 변수 (card.css가 읽는다) */
	static final String LAYOUT_VARIABLES = "--card-w:" + px(LayoutSpec.WIDTH) + ";--card-h:" + px(LayoutSpec.HEIGHT)
			+ ";--body-min:" + px(LayoutSpec.BODY_MIN) + ";--gutter:" + px(LayoutSpec.GUTTER) + ";--band-h:" + px(Math.round(LayoutSpec.BAND * LayoutSpec.HEIGHT))
			+ ";--band-pad:" + px(LayoutSpec.BAND_PAD) + ";--band-fade:" + px(LayoutSpec.BAND_FADE)
			+ ";--panel-pad:" + px(LayoutSpec.PANEL_PAD)
			+ ";--quiet-band-h:" + px(LayoutSpec.QUIET_BAND) + ";--side-box-w:" + px(LayoutSpec.BESIDE_BOX)
			+ share("mixed-panel", LayoutSpec.MIXED_PANEL) + share("top-panel", LayoutSpec.TOP_PANEL) + share("side-panel", LayoutSpec.SIDE_PANEL)
			+ ";--veil-base:" + LayoutSpec.VEIL_BASE + ";--veil-max:" + LayoutSpec.VEIL_MAX
			+ ";--text-contrast:" + LayoutSpec.TEXT_CONTRAST + ";--veil-height:" + percent(LayoutSpec.VEIL_HEIGHT)
			+ ";--veil-middle:" + LayoutSpec.VEIL_MIDDLE + ";--veil-stop:" + percent(LayoutSpec.VEIL_STOP)
			+ share("cutout-panel", LayoutSpec.CUTOUT_PANEL) + share("quiet-panel", LayoutSpec.QUIET_PANEL) + ";";

	private CardPage() {
	}

	/** 문서 머리부터 body 여는 태그까지. rootVariables는 :root에 넣을 색 변수 ("--bg:…;") */
	static StringBuilder open(String css, String rootVariables) {
		return new StringBuilder("<!doctype html><html lang=\"ko\"><head><meta charset=\"utf-8\"><style>")
				.append(css.replace("{{fontUrl}}", CardHtml.ORIGIN + "/font.woff2"))
				.append(":root{").append(rootVariables).append(LAYOUT_VARIABLES).append("}</style></head><body>");
	}

	/** 카드 색과 사진 없는 카드의 밝은 톤 */
	static String colors(Palette colors) {
		Palette soft = colors.light();
		return "--bg:" + colors.background() + ";--fg:" + colors.foreground() + ";--light-bg:" + soft.background()
				+ ";--light-fg:" + soft.foreground() + ";";
	}

	static String div(String cls, String text) {
		return "<div class=\"" + cls + "\">" + HtmlUtils.htmlEscape(text == null ? "" : text) + "</div>";
	}

	private static String px(long value) {
		return value + "px";
	}

	private static String share(String name, LayoutSpec.Share share) {
		return ";--" + name + "-min:" + percent(share.min()) + ";--" + name + "-max:" + percent(share.max());
	}

	/** 0.22 → "22%" (소수 첫째 자리까지, 끝의 0은 뺀다) */
	private static String percent(double share) {
		return String.format(Locale.ROOT, "%.1f", share * 100).replaceAll("\\.0$", "") + "%";
	}
}
