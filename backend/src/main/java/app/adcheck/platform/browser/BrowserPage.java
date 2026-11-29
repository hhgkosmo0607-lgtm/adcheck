package app.adcheck.platform.browser;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.*;

/** 네트워크는 호출자가 검사한 바이트만 공급한다. 브라우저가 직접 주소를 열지 않는다. */
public final class BrowserPage {
    static final int MAX_REQUESTS = 96;
    public record Request(String url, String method, byte[] body, Map<String, String> headers) { }
    public record Resource(String contentType, byte[] body, Map<String, String> headers) {
        public Resource(String contentType, byte[] body) { this(contentType, body, Map.of()); }
    }
    public record Content(String text, String html) { }
    public Content read(String url, Function<Request, Resource> loader) {
        return read(url, loader, System.nanoTime() + 20_000_000_000L);
    }
    public Content read(String url, Function<Request, Resource> loader, long deadline) {
        int[] requests = {0};
        int[] bytes = {0};
        long[] lastRequest = {System.nanoTime()};
        try (var playwright = Playwright.create();
             var browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true).setTimeout(5000));
             var context = browser.newContext(new Browser.NewContextOptions().setServiceWorkers(ServiceWorkerPolicy.BLOCK))) {
            context.route("**/*", route -> {
                String type = route.request().resourceType();
                if (!Set.of("document", "script", "stylesheet", "xhr", "fetch").contains(type)
                        || Trackers.blocks(route.request().url(), route.request().headers())
                        || ++requests[0] > MAX_REQUESTS || bytes[0] >= 8_000_000 || System.nanoTime() >= deadline) { route.abort(); return; }
                lastRequest[0] = System.nanoTime();
                try {
                    var request = route.request();
                    byte[] body = request.postDataBuffer();
                    if (body != null && body.length > 64_000) { route.abort(); return; }
                    var resource = loader.apply(new Request(request.url(), request.method(), body, request.headers()));
                    bytes[0] += resource.body().length;
                    if (bytes[0] > 8_000_000) { route.abort(); return; }
                    route.fulfill(new Route.FulfillOptions().setHeaders(resource.headers()).setContentType(resource.contentType()).setBodyBytes(resource.body()));
                } catch (RuntimeException e) { route.abort(); }
            });
            context.routeWebSocket("**/*", socket -> socket.close());
            var page = context.newPage();
            page.setDefaultTimeout(1500);
            if (System.nanoTime() >= deadline) throw new IllegalStateException("읽기 시간이 지났어요");
            page.navigate(url, new Page.NavigateOptions().setWaitUntil(WaitUntilState.DOMCONTENTLOADED).setTimeout(Math.min(8000, Math.max(1, (deadline - System.nanoTime()) / 1_000_000))));
            try { page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(Math.min(2000, Math.max(1, (deadline - System.nanoTime()) / 1_000_000)))); }
            catch (TimeoutError ignored) { /* 계속 통신하는 페이지도 읽는다 */ }
            for (int i = 0; i < 6 && System.nanoTime() < deadline; i++) {
                page.evaluate("window.scrollBy(0, Math.max(innerHeight, document.body.scrollHeight / 5))");
                page.waitForTimeout(400);
            }
            // 스크롤 뒤 불러오는 후기: 새 요청이 0.7초 없을 때까지(최대 2.5초) 기다린다
            long quietUntil = Math.min(deadline, System.nanoTime() + 2_500_000_000L);
            while (System.nanoTime() - lastRequest[0] < 700_000_000L && System.nanoTime() < quietUntil) page.waitForTimeout(200);
            try { page.locator("[id*=review i], [class*=review i]").first().waitFor(new Locator.WaitForOptions().setTimeout(Math.min(1000, Math.max(1, (deadline - System.nanoTime()) / 1_000_000)))); }
            catch (TimeoutError ignored) { /* 후기가 없는 페이지 */ }
            return new Content((String) page.evaluate("""
                    () => {
                      const body = document.body.innerText;
                      if (body.length <= 12000) return body;
                      const review = [...document.querySelectorAll('[id*=review i], [class*=review i]')]
                        .filter(el => el instanceof HTMLElement && el.offsetHeight > 0)
                        .map(el => el.innerText).filter(text => text.length > 20 && text.length <= 6000)
                        .join('\\n').slice(0, 6000);
                      return body.slice(0, 6000) + '\\n' + (review || body.slice(-6000));
                    }
                    """),
                    (String) page.evaluate("document.documentElement.outerHTML.slice(0, 1500000)"));
        }
    }
}
