package app.adcheck.catalog.adapter.out.web;

import static org.assertj.core.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import app.adcheck.platform.browser.BrowserPage;
import app.adcheck.catalog.application.ReviewFinder;

/** 외부 접속 없이 고정 HTML을 크로미움에 공급한다. -Prender로만 실행한다. */
@Tag("render")
class SalesPageBrowserTest {
    private BrowserPage.Content read(String name) throws Exception {
        byte[] html;
        try (var in = getClass().getResourceAsStream("/sales-page/" + name + ".html")) { html = in.readAllBytes(); }
        return new BrowserPage().read("https://fixture.invalid/product", url -> new BrowserPage.Resource("text/html; charset=utf-8", html));
    }
    @Test void javascriptReviewIsReadAndVerified() throws Exception {
        var page = read("dynamic");
        assertThat(page.text()).contains("정말 쓰기 편해요", "부드러운 면 소재");
        assertThat(ReviewFinder.verified(java.util.List.of("정말 쓰기 편해요", "가짜 후기"), page.text(), "https://fixture.invalid/product")).hasSize(1);
    }
    /** 처음 HTML에 "Review" 제목·상품 표·긴 설명이 있어도 후기는 늦게 따로 온다. 광고 요청 80개가 한도를 먼저 쓰면 안 된다. */
    @Test void reviewsFromLateApiSurviveManyTrackerRequests() throws Exception {
        byte[] html, json;
        try (var in = getClass().getResourceAsStream("/sales-page/review-api.html")) { html = in.readAllBytes(); }
        try (var in = getClass().getResourceAsStream("/sales-page/review-api.json")) { json = in.readAllBytes(); }
        var asked = new java.util.ArrayList<String>();
        var page = new BrowserPage().read("https://fixture.invalid/product", request -> {
            asked.add(request.url());
            return request.url().contains("/api/reviews/")
                    ? new BrowserPage.Resource("application/json", json)
                    : new BrowserPage.Resource("text/html; charset=utf-8", html);
        });
        assertThat(page.text()).contains("출퇴근용으로 구매했어요 사이즈도 적당하네요");
        assertThat(asked).noneMatch(url -> url.contains("google"));
        assertThat(ReviewFinder.verified(java.util.List.of("데일리로 쓰기에 16 크기가 딱 좋아요"), page.text(), "https://fixture.invalid/product")).hasSize(1);
    }
    @Test void tableBecomesSpecCandidates() throws Exception {
        assertThat(PageSpecs.extract(read("table").html())).hasSize(2);
    }
    @Test void emptyPageHasNoCandidates() throws Exception {
        assertThat(PageSpecs.extract(read("empty").html())).isEmpty();
    }
}
