package app.briefly.ad.adapter.out.render;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Route;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import app.briefly.ad.domain.render.LayoutSpec;
import app.briefly.ad.domain.render.RenderInput;

/** 크로미움 수명과 글꼴 파일 응답을 맡는다. 호출은 CardRenderer에서 동기화한다. */
final class Chromium {
	private static final Logger log = LoggerFactory.getLogger(CardRenderer.class);
	private final byte[] font;
	private Playwright playwright;
	private Browser browser;

	Chromium() {
		try {
			font = new ClassPathResource("render/fonts/PretendardVariable.woff2").getContentAsByteArray();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	BrowserContext newContext() {
		return browser().newContext(new Browser.NewContextOptions()
				.setViewportSize(LayoutSpec.WIDTH, LayoutSpec.HEIGHT).setDeviceScaleFactor(1));
	}

	void serve(Route route, Map<String, RenderInput.Image> files) {
		String path = route.request().url().substring(CardHtml.ORIGIN.length());
		if (path.equals("/font.woff2")) {
			route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType("font/woff2").setBodyBytes(font));
			return;
		}
        if (path.matches("/fonts/[A-Za-z0-9-]+\\.woff2")) {
            var resource = new ClassPathResource("render" + path);
            if (!resource.exists()) {
                route.fulfill(new Route.FulfillOptions().setStatus(404));
                return;
            }
            try {
                route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType("font/woff2")
                        .setBodyBytes(resource.getContentAsByteArray()));
            } catch (IOException e) { throw new UncheckedIOException(e); }
            return;
        }
		RenderInput.Image img = files.get(path);
		if (img == null) {
			route.fulfill(new Route.FulfillOptions().setStatus(404));
			return;
		}
		route.fulfill(new Route.FulfillOptions().setStatus(200).setContentType(img.contentType()).setBodyBytes(img.bytes()));
	}

	private Browser browser() {
		if (browser == null || !browser.isConnected()) {
			log.info("Playwright 크로미움 시작");
			if (playwright == null) playwright = Playwright.create();
			browser = playwright.chromium().launch();
		}
		return browser;
	}

	void close() {
		if (browser != null) browser.close();
		if (playwright != null) playwright.close();
	}
}
