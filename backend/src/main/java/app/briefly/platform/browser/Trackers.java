package app.briefly.platform.browser;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 글 읽기에 필요 없는 광고·분석 요청. 쇼핑몰은 이런 요청이 수십 개라 요청 한도를 먼저 써 버려
 * 늦게 오는 후기 요청이 막힌다. 막아도 페이지 글은 그대로 뜬다.
 */
final class Trackers {
    private Trackers() { }

    private static final List<String> HOSTS = List.of(
            "googletagmanager.com", "google-analytics.com", "analytics.google.com", "doubleclick.net",
            "googleadservices.com", "googlesyndication.com", "facebook.net", "facebook.com", "criteo.com", "criteo.net",
            "daumcdn.net", "daum.net", "kakaocdn.net", "wcs.naver.net", "wcs.naver.com", "veta.naver.com", "pstatic.net",
            "onetag.co.kr", "megadata.co.kr", "mediacategory.com", "ipify.org", "clarity.ms", "hotjar.com",
            "tiktok.com", "analytics.tiktok.com", "branch.io", "appsflyer.com", "amplitude.com", "mixpanel.com");

    /** 광고·분석 주소, 다른 페이지 미리 받기(Next.js prefetch), reCAPTCHA. */
    static boolean blocks(String url, Map<String, String> headers) {
        if (headers.containsKey("next-router-prefetch") || headers.containsKey("purpose") && "prefetch".equals(headers.get("purpose"))) return true;
        URI uri;
        try { uri = URI.create(url); } catch (IllegalArgumentException e) { return false; }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (path.startsWith("/recaptcha/") || path.startsWith("/_vercel/insights")) return true;
        return HOSTS.stream().anyMatch(h -> host.equals(h) || host.endsWith("." + h));
    }
}
