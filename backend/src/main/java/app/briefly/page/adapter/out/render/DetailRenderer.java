package app.briefly.page.adapter.out.render;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.ScreenshotType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;

import app.briefly.page.application.port.PagePainter;

/**
 * 상세페이지 → 폭 860px JPEG 여러 장. HTML/CSS로 짜고 Playwright(크로미움)로 찍는다.
 * 한 번에 한 편만 그리고, 그릴 때마다 크로미움을 띄웠다가 닫는다 (광고 카드 렌더러와 브라우저를 같이 쓰지 않는다).
 */
public class DetailRenderer implements PagePainter {

	static final int WIDTH = 860;
	/** 한 장의 높이 한도. 구역 경계에서만 자르므로 구역 하나가 이보다 길면 그 장만 더 길다 */
	static final int MAX_SLICE = 1600;

	private static final Logger log = LoggerFactory.getLogger(DetailRenderer.class);
	private static final String READY = "() => document.fonts.ready.then(() => Promise.all([...document.images].map(i => i.decode().catch(() => null))))";
	private static final String BOTTOMS = "() => [...document.querySelectorAll('body > section')].map(s => Math.round(s.getBoundingClientRect().bottom + window.scrollY))";
	/** 글이 칸 밖으로 나간 요소 수 (가로로 넘친 것) */
	static final String OVERFLOW = "() => [...document.querySelectorAll('body *')].filter(e => e.scrollWidth > e.clientWidth + 1 || e.getBoundingClientRect().right > 861).length";

	private final String css;
	private final byte[] font;

	public DetailRenderer() {
		try {
			css = new ClassPathResource("render/page/detail.css").getContentAsString(StandardCharsets.UTF_8);
			font = new ClassPathResource("render/fonts/PretendardVariable.woff2").getContentAsByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public synchronized List<byte[]> paint(Sheet sheet) {
		String html = DetailHtml.build(css, sheet);
		log.info("상세페이지 그리기 시작 (구역 {}개)", sheet.draft().sections().size());
		try (Playwright playwright = Playwright.create();
				Browser browser = playwright.chromium().launch();
				BrowserContext context = browser.newContext(new Browser.NewContextOptions().setViewportSize(WIDTH, 1200).setDeviceScaleFactor(1))) {
			context.route(DetailHtml.ORIGIN + "/**", route -> serve(route, html, sheet));
			Page page = context.newPage();
			page.navigate(DetailHtml.ORIGIN + "/page.html");
			page.evaluate(READY);
			if (page.evaluate(OVERFLOW) instanceof Number n && n.intValue() > 0) log.warn("상세페이지에 가로로 넘친 글이 {}곳 있습니다", n);
			var bottoms = new ArrayList<Integer>();
			if (page.evaluate(BOTTOMS) instanceof List<?> list) list.forEach(v -> bottoms.add(((Number) v).intValue()));
			var out = new ArrayList<byte[]>();
			for (var slice : DetailSlices.cut(bottoms, MAX_SLICE)) {
				out.add(page.screenshot(new Page.ScreenshotOptions().setType(ScreenshotType.JPEG).setQuality(90).setFullPage(true)
						.setClip(0, slice.top(), WIDTH, slice.height())));
			}
			return out;
		}
	}

	/** 우리가 만든 주소만 답한다: 페이지, 글꼴, 구역 사진 */
	private void serve(Route route, String html, Sheet sheet) {
		String path = route.request().url().substring(DetailHtml.ORIGIN.length());
		if (path.equals("/page.html")) {
			route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType("text/html; charset=utf-8").setBody(html));
		} else if (path.equals("/font.woff2")) {
			route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType("font/woff2").setBodyBytes(font));
		} else if (path.startsWith("/photo/") && photo(sheet, path.substring("/photo/".length())) instanceof Photo photo) {
			route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType(photo.contentType()).setBodyBytes(photo.bytes()));
		} else {
			route.fulfill(new Route.FulfillOptions().setStatus(404));
		}
	}

	private static Photo photo(Sheet sheet, String id) {
		try {
			return sheet.photos().get(UUID.fromString(id));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
