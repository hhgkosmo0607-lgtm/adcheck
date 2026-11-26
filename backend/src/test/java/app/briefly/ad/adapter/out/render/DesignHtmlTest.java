package app.briefly.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** AI가 쓴 HTML·CSS에서 스크립트·이벤트 속성·위험한 태그·@import를 지운다 (CSP·요청 차단과 함께 이중으로 막는다). */
class DesignHtmlTest {

	@Test
	void scriptsEventsAndBannedTagsAreRemoved() {
		String html = DesignHtml.cleanHtml("""
				<div class="a" onclick="x()" onLoad='y()'><script>alert(1)</script><iframe src="https://e.com"></iframe>
				<a href="javascript:alert(1)">x</a><h1 data-slot="title"></h1><SCRIPT src=evil.js></div>""");
		assertThat(html).doesNotContainIgnoringCase("script").doesNotContainIgnoringCase("onclick")
				.doesNotContainIgnoringCase("onload").doesNotContain("iframe").doesNotContain("javascript:")
				.contains("<h1 data-slot=\"title\"></h1>");
	}

	@Test
	void cssImportsAndStyleBreakoutsAreRemoved() {
		String css = DesignHtml.cleanCss("@import url('https://fonts.example/x.css'); h1{color:red}</style><script>");
		assertThat(css).doesNotContain("@import").doesNotContainIgnoringCase("</style").contains("h1{color:red}");
	}

	/** 실제 AI 답에서 발견: "#canvas .card-1 h1"처럼 띄어 써서 카드별 스타일이 하나도 안 먹었다 */
	@Test
	void cardSelectorWrittenWithSpaceIsJoined() {
		assertThat(DesignHtml.cleanCss("#canvas .card-1 [data-slot=title]{font-size:100px}#canvas .cover{}"))
				.isEqualTo("#canvas.card-1 [data-slot=title]{font-size:100px}#canvas .cover{}");
	}

	@Test
	void pageAllowsOnlyOurOrigin() {
		String page = DesignHtml.page("h1{}", "<h1 data-slot=\"title\"></h1>", "card-1 cover", "--photo:none");
		assertThat(page).contains("Content-Security-Policy").contains("default-src 'none'")
				.contains("img-src " + CardHtml.ORIGIN).contains("id=\"canvas\" class=\"card-1 cover\"");
	}
}
