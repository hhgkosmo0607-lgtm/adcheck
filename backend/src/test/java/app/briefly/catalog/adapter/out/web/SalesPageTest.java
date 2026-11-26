package app.briefly.catalog.adapter.out.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.Charset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 판매 페이지 읽기: 내부망 주소는 열지 않고(SSRF), 쇼핑몰 HTML에서 글만 뽑는다. */
class SalesPageTest {

	@ParameterizedTest
	@ValueSource(strings = { "127.0.0.1", "10.0.0.5", "172.16.3.4", "192.168.0.1", "169.254.169.254", "100.64.1.1",
			"0.0.0.0", "::1", "fc00::1", "fe80::1" })
	void internalAddressesAreBlocked(String ip) throws Exception {
		assertThat(SafeAddress.isPublic(InetAddress.getByName(ip))).as(ip).isFalse();
	}

	@Test
	void publicAddressIsAllowed() throws Exception {
		assertThat(SafeAddress.isPublic(InetAddress.getByName("8.8.8.8"))).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = { "file:///etc/passwd", "ftp://example.com/a", "http://example.com:8080/a",
			"http://user:pw@example.com/", "http://localhost/admin", "http://127.0.0.1/" })
	void unsafeUrlsAreRejected(String url) {
		assertThatThrownBy(() -> SafeAddress.check(URI.create(url))).isInstanceOf(SafeAddress.BlockedAddress.class);
	}

	@Test
	void readingALocalAddressFailsWithAMessageInsteadOfConnecting() {
		var r = new SalesPage().read("http://127.0.0.1/secret");
		assertThat(r.ok()).isFalse();
		assertThat(r.problem()).contains("읽을 수 없어요");
		assertThat(new SalesPage().read("not a url at all").problem()).isNotBlank();
	}

	@Test
	void textKeepsMetaAndBodyButDropsScripts() {
		String html = """
				<html><head><meta property="og:title" content="소복 린넨 셔츠">
				<meta name="description" content="린넨 100% 데일리 셔츠">
				<script>var secret = "x";</script><style>.a{}</style></head>
				<body><div>소재 : 린넨 100%</div><p>세탁 : 손세탁 권장<br>사이즈 : FREE</p>
				<div>소재 : 린넨 100%</div></body></html>
				""";
		String text = PageText.toText(html);
		assertThat(text).contains("소복 린넨 셔츠", "린넨 100% 데일리 셔츠", "소재 : 린넨 100%", "세탁 : 손세탁 권장", "사이즈 : FREE");
		assertThat(text).doesNotContain("secret", ".a{}");
		// 같은 줄은 한 번만
		assertThat(text.split("소재 : 린넨 100%", -1)).hasSize(2);
	}

	@Test
	void charsetComesFromHeaderOrMeta() {
		assertThat(PageText.charset("text/html; charset=EUC-KR", new byte[0])).isEqualTo(Charset.forName("EUC-KR"));
		byte[] meta = "<meta charset=\"euc-kr\">".getBytes();
		assertThat(PageText.charset("text/html", meta)).isEqualTo(Charset.forName("EUC-KR"));
		assertThat(PageText.charset("text/html", new byte[0]).name()).isEqualTo("UTF-8");
	}

	@Test
	void imageUrlsPutTheMainImageFirstAndSkipIconsAndLogos() {
		String html = """
				<html><head>
				<meta property="og:image" content="https://cdn.shop.com/main.jpg">
				</head><body>
				<img src="/logo.png"><img src="//cdn.shop.com/detail/01.jpg">
				<img data-src="images/02.jpg" src="images/blank.gif">
				<img srcset="a-1x.jpg 1x, a-2x.jpg 2x">
				<img src="https://cdn.shop.com/main.jpg">
				<img src="/img/icon_cart.png"><img src="data:image/png;base64,AAAA">
				<img src="/sprite/kakao.png">
				</body></html>
				""";
		var urls = PageImages.extractImageUrls(html, URI.create("https://shop.com/product/12"));
		assertThat(urls).containsExactly("https://cdn.shop.com/main.jpg", "https://cdn.shop.com/detail/01.jpg",
				"https://shop.com/product/images/02.jpg", "https://shop.com/product/a-2x.jpg");
	}

	/** 실제 쇼핑몰(Next.js)에서 발견: 소재·사이즈 설명과 사진 주소가 HTML이 아니라 페이지 안 JSON에 있었다 */
	@Test
	void textAndImagesInsideNextDataJsonAreRead() {
		String html = """
				<html><head><meta property="og:image" content="https://cdn.shop.com/main_500.jpg"></head><body><div>상품 페이지</div>
				<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"data":{
				  "goodsNo":6193143,"track":"abc_def-123","url":"https://shop.com/x",
				  "specDesc":"cotton 75% nylon 25%\\nSIZE - 총 : 127cm 어깨 : 62cm\\n*모델 183cm",
				  "goodsContents":"<img src=x>",
				  "images":["//cdn.shop.com/goods/1_big.jpg?w=1200","https://cdn.shop.com/static/icon_cart.png","https://cdn.shop.com/goods/2_big.webp"]
				}}}}</script></body></html>
				""";
		String text = PageText.toText(html);
		assertThat(text).contains("cotton 75% nylon 25%", "SIZE - 총 : 127cm 어깨 : 62cm", "*모델 183cm");
		assertThat(text).doesNotContain("abc_def-123", "<img", "https://shop.com/x");
		var urls = PageImages.extractImageUrls(html, URI.create("https://shop.com/p/1"));
		assertThat(urls).containsExactly("https://cdn.shop.com/main_500.jpg", "https://cdn.shop.com/goods/1_big.jpg?w=1200",
				"https://cdn.shop.com/goods/2_big.webp");
	}

	/** 처음 HTML에 "Review" 제목·상품 표·긴 설명이 있어도 후기 글은 없다. 후기 찾기는 브라우저로, 상세·장점은 처음 HTML로 읽는다. */
	@Test
	void reviewSearchRendersEvenWhenFirstHtmlLooksComplete() throws Exception {
		String html;
		try (var in = getClass().getResourceAsStream("/sales-page/review-api.html")) { html = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
		String text = PageText.toText(html);
		var specs = PageSpecs.extract(html);
		assertThat(text).contains("Review").hasSizeGreaterThan(1500);
		assertThat(specs).isNotEmpty();
		assertThat(SalesPage.needsBrowser(text, specs, false)).isFalse();
		assertThat(SalesPage.needsBrowser(text, specs, true)).isTrue();
	}
}
