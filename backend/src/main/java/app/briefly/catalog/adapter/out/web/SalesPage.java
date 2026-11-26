package app.briefly.catalog.adapter.out.web;

import java.io.IOException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;

import org.springframework.stereotype.Component;
import app.briefly.platform.browser.BrowserPage;

import app.briefly.catalog.adapter.out.web.SafeAddress.BlockedAddress;
import app.briefly.catalog.application.port.SalesPageReader;
import app.briefly.shared.domain.ProductSpecs.SpecLine;

/**
 * 판매 페이지 글 읽기 (간편 모드의 장점 찾기용).
 * 사용자가 넣은 주소를 서버가 열기 때문에 내부망 접근(SSRF)을 막는다: http(s)·기본 포트만, 사설·루프백·링크로컬 주소 거절,
 * 리다이렉트도 매번 다시 검사, 시간·크기 제한. (DNS 재바인딩까지 막으려면 운영에서 외부 전용 프록시를 거치게 한다)
 * 상세 설명이 이미지뿐인 쇼핑몰은 글이 거의 없다. 그럴 땐 사진으로 장점을 찾는다.
 */
@Component
public class SalesPage implements SalesPageReader {

	static final int MAX_BYTES = 1_500_000;
	static final int MAX_REDIRECTS = 3;
	static final int MAX_IMAGE_BYTES = 8_000_000;
	public static final int MAX_CANDIDATES = PageImages.MAX_CANDIDATES;

	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
			.followRedirects(HttpClient.Redirect.NEVER).build();

	/**
	 * 주소를 안전하게 가져온다: 주소마다(리다이렉트 포함) 내부망 검사, 시간·크기 제한.
	 * @param accept Accept 헤더 @param maxBytes 이보다 크면 잘라서 읽는다(페이지) 또는 거절한다(이미지)
	 */
	Fetched fetch(URI start, String accept, int maxBytes, boolean rejectIfTooBig) throws FetchFailed {
        return fetch(start, accept, maxBytes, rejectIfTooBig, System.nanoTime() + 8_000_000_000L);
    }

    private Fetched fetch(URI start, String accept, int maxBytes, boolean rejectIfTooBig, long deadline) throws FetchFailed {
        return fetch(start, accept, maxBytes, rejectIfTooBig, deadline, null);
    }

    private Fetched fetch(URI start, String accept, int maxBytes, boolean rejectIfTooBig, long deadline,
            BrowserPage.Request browserRequest) throws FetchFailed {
		try {
			URI uri = start;
            String method = browserRequest == null ? "GET" : browserRequest.method();
            byte[] requestBody = browserRequest == null ? null : browserRequest.body();
            if (!Set.of("GET", "HEAD", "POST", "OPTIONS").contains(method)) throw new FetchFailed("지원하지 않는 페이지 요청이에요");
			for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
				SafeAddress.check(uri);
				long remaining = deadline - System.nanoTime();
                if (remaining <= 0) throw new FetchFailed("읽기 시간이 지났어요");
                var builder = HttpRequest.newBuilder(uri).timeout(Duration.ofNanos(remaining))
						.header("User-Agent", "Mozilla/5.0 (compatible; BrieflyBot/1.0)")
						.header("Accept", accept);
                if (browserRequest != null) {
                    for (String header : List.of("content-type", "origin", "referer", "accept-language")) {
                        String value = browserRequest.headers().get(header);
                        if (value != null) builder.header(header, value);
                    }
                    if (uri.getHost().equalsIgnoreCase(start.getHost())) {
                        for (String header : List.of("cookie", "authorization")) {
                            String value = browserRequest.headers().get(header);
                            if (value != null) builder.header(header, value);
                        }
                    }
                }
                var req = builder.method(method, requestBody == null
                        ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(requestBody)).build();
				HttpResponse<byte[]> res = http.send(req, info -> new PageBody(maxBytes));
				int code = res.statusCode();
				if (code >= 300 && code < 400) {
					String location = res.headers().firstValue("location").orElse(null);
					if (location == null) throw new FetchFailed("주소가 열리지 않았어요");
                    if (code == 303 || ((code == 301 || code == 302) && method.equals("POST"))) {
                        method = "GET"; requestBody = null;
                    }
					uri = uri.resolve(location);
					continue;
				}
				if (code != 200) {
					throw new FetchFailed("주소가 열리지 않았어요 (" + code + ")");
				}
				String type = res.headers().firstValue("content-type").orElse("").toLowerCase(Locale.ROOT);
				byte[] body = res.body();
				if (body.length > maxBytes) {
					if (rejectIfTooBig) throw new FetchFailed("파일이 너무 커요");
					body = Arrays.copyOf(body, maxBytes);
				}
				var headers = new HashMap<String, String>();
                for (String header : List.of("access-control-allow-origin", "access-control-allow-credentials",
                        "access-control-allow-methods", "access-control-allow-headers")) {
                    res.headers().firstValue(header).ifPresent(value -> headers.put(header, value));
                }
                var cookies = res.headers().allValues("set-cookie");
                if (!cookies.isEmpty()) headers.put("set-cookie", String.join("\n", cookies));
                return new Fetched(uri, type, body, Map.copyOf(headers));
			}
			throw new FetchFailed("주소가 너무 여러 번 이동해요");
		} catch (IllegalArgumentException | UnknownHostException e) {
			throw new FetchFailed("주소를 확인해주세요");
		} catch (BlockedAddress e) {
			throw new FetchFailed("이 주소는 읽을 수 없어요 (http/https 공개 주소만)");
		} catch (IOException e) {
			throw new FetchFailed("연결하지 못했어요");
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new FetchFailed("읽다가 멈췄어요");
		}
	}

	public Result read(String url) {
		return read(url, false);
	}

	public Result readReviews(String url) {
		return read(url, true);
	}

	/** 처음 HTML로 충분한지. 후기는 제목("Review")만 있고 글은 늦게 오는 페이지가 많아 후기 찾기는 늘 브라우저로 읽는다. */
	static boolean needsBrowser(String text, List<SpecLine> specs, boolean reviews) {
		return reviews || text.length() < 1500 || specs.isEmpty();
	}

	private Result read(String url, boolean reviews) {
		if (url == null || url.isBlank()) return Result.fail(null);
        long deadline = System.nanoTime() + 20_000_000_000L;
		try {
			Fetched f = fetch(URI.create(url.strip()), "text/html,text/plain;q=0.9", MAX_BYTES, false,
                    Math.min(deadline, System.nanoTime() + 8_000_000_000L));
			if (!f.contentType().isEmpty() && !f.contentType().contains("html") && !f.contentType().contains("text/plain")) {
				return Result.fail("웹페이지 주소가 아니에요");
			}
			String html = new String(f.body(), PageText.charset(f.contentType(), f.body()));
            String text = PageText.toText(html);
            var specs = PageSpecs.extract(html);
            if (needsBrowser(text, specs, reviews)) {
                try {
                    var content = new BrowserPage().read(f.finalUri().toString(), address -> {
                        try {
                            var resource = fetch(URI.create(address.url()), "*/*", MAX_BYTES, true, Math.min(deadline, System.nanoTime() + 5_000_000_000L), address);
                            return new BrowserPage.Resource(resource.contentType(), resource.body(), resource.headers());
                        } catch (FetchFailed e) { throw new IllegalArgumentException("페이지 요청 거절", e); }
                    }, deadline);
                    if (!content.text().isBlank()) text = content.text();
                    var rendered = PageSpecs.extract(content.html());
                    if (!rendered.isEmpty()) specs = rendered;
                } catch (RuntimeException e) { /* 브라우저 실패 시 처음 HTML을 쓴다 */ }
            }
			if (text.length() < 30 && specs.isEmpty()) {
				return Result.fail("판매 페이지에서 글을 거의 찾지 못했어요. 상세 설명이 이미지로 되어 있으면 사진으로 찾아요");
			}
			return new Result(text, null, specs);
		} catch (IllegalArgumentException e) {
			return Result.fail("판매 링크 주소를 확인해주세요");
		} catch (FetchFailed e) {
			return Result.fail("판매 페이지: " + e.getMessage());
		}
	}

	/** 판매 페이지의 사진 후보 주소 (대표 이미지가 앞). 아이콘·로고·배너처럼 보이는 것은 뺀다. */
	public List<String> imageUrls(String url) throws FetchFailed {
		if (url == null || url.isBlank()) throw new FetchFailed("판매 링크가 없어요");
		URI page;
		try {
			page = URI.create(url.strip());
		} catch (IllegalArgumentException e) {
			throw new FetchFailed("판매 링크 주소를 확인해주세요");
		}
		Fetched f = fetch(page, "text/html", MAX_BYTES, false);
		return PageImages.extractImageUrls(new String(f.body(), PageText.charset(f.contentType(), f.body())), f.finalUri());
	}

	/** 사진 한 장 받기. 이미지 형식·크기를 확인한다. */
	public Fetched image(String url) throws FetchFailed {
		Fetched f;
		try {
			f = fetch(URI.create(url.strip()), "image/jpeg,image/png,image/webp", MAX_IMAGE_BYTES, true);
		} catch (IllegalArgumentException e) {
			throw new FetchFailed("사진 주소를 확인해주세요");
		}
		String type = f.contentType().split(";")[0].strip();
		if (!Set.of("image/jpeg", "image/png", "image/webp").contains(type)) {
			throw new FetchFailed("JPEG, PNG, WebP 사진만 가져올 수 있어요");
		}
		return new Fetched(f.finalUri(), type, f.body());
	}
}
