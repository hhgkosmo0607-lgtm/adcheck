package app.adcheck.platform.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import app.adcheck.platform.config.AdcheckProperties;

/** 화면 주소 선택과 주소 앞부분에 의존하지 않는 서명을 확인한다. */
class SignedUrlsTest {
	private static final String PUBLIC = "https://images.example.test:8443";
	private static final String BROWSER = "http://localhost:8080";
	private static final String PATH = "user/cards/card-01.jpg";
	private static final Duration TTL = Duration.ofHours(1);

	@AfterEach
	void clearRequest() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	void publicRequestUsesPublicBaseUrl() {
		request("images.example.test", null);
		assertBase(urls(BROWSER).url(PATH, TTL), PUBLIC);
	}

	@Test
	void localRequestUsesBrowserBaseUrl() {
		request("localhost", null);
		assertBase(urls(BROWSER).url(PATH, TTL), BROWSER);
	}

	@Test
	void noRequestUsesBrowserBaseUrl() {
		assertBase(urls(BROWSER).url(PATH, TTL), BROWSER);
	}

	@ParameterizedTest
	@ValueSource(strings = { "images.example.test", "IMAGES.EXAMPLE.TEST:443",
			" images.example.test:9443 , internal.proxy:8080" })
	void forwardedPublicHostUsesPublicBaseUrl(String forwardedHost) {
		request("localhost", forwardedHost);
		assertBase(urls(BROWSER).url(PATH, TTL), PUBLIC);
	}

	@ParameterizedTest
	@ValueSource(strings = { "other.example.test", "images.example.test.attacker.test", "bad host",
			"localhost, images.example.test" })
	void otherOrInvalidForwardedHostUsesBrowserBaseUrl(String forwardedHost) {
		request("images.example.test", forwardedHost);
		assertBase(urls(BROWSER).url(PATH, TTL), BROWSER);
	}

	@Test
	void hostComparisonIgnoresCaseAndPort() {
		var base = new ImageBaseUrl(PUBLIC, BROWSER);
		assertThat(base.select("IMAGES.EXAMPLE.TEST:443", null)).isEqualTo(PUBLIC);
		assertThat(base.select("other.example.test:8443", null)).isEqualTo(BROWSER);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { " ", PUBLIC })
	void deploymentUsesPublicBaseUrlInEveryContext(String browserBaseUrl) {
		var urls = urls(browserBaseUrl);
		assertBase(urls.url(PATH, TTL), PUBLIC);
		request("localhost", null);
		assertBase(urls.url(PATH, TTL), PUBLIC);
		request("images.example.test", null);
		assertBase(urls.url(PATH, TTL), PUBLIC);
	}

	@Test
	void publicUrlAlwaysUsesPublicBaseUrl() {
		var urls = urls(BROWSER);
		assertBase(urls.publicUrl(PATH, TTL), PUBLIC);
		request("localhost", null);
		assertBase(urls.publicUrl(PATH, TTL), PUBLIC);
	}

	@Test
	void signatureWorksAcrossBasesAndRejectsChanges() {
		var urls = urls(BROWSER);
		request("localhost", null);
		String localUrl = urls.url(PATH, TTL);
		request("images.example.test", null);
		String publicUrl = urls.url(PATH, TTL);
		for (String url : new String[] { localUrl, publicUrl, urls.publicUrl(PATH, TTL) }) {
			var query = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
			long exp = Long.parseLong(query.getFirst("exp"));
			String sig = query.getFirst("sig");
			assertThat(urls.verify(PATH, exp, sig)).isTrue();
			assertThat(urls.verify("other/card.jpg", exp, sig)).isFalse();
			assertThat(urls.verify(PATH, exp + 1, sig)).isFalse();
			assertThat(urls.verify(PATH, exp, sig + "x")).isFalse();
			String movedUrl = BROWSER + URI.create(url).getRawPath() + "?" + URI.create(url).getRawQuery();
			var movedQuery = UriComponentsBuilder.fromUriString(movedUrl).build().getQueryParams();
			assertThat(urls.verify(PATH, Long.parseLong(movedQuery.getFirst("exp")),
					movedQuery.getFirst("sig"))).isTrue();
		}
		String expired = urls.url(PATH, Duration.ofSeconds(-10));
		var query = UriComponentsBuilder.fromUriString(expired).build().getQueryParams();
		assertThat(urls.verify(PATH, Long.parseLong(query.getFirst("exp")), query.getFirst("sig"))).isFalse();
	}

	private static SignedUrls urls(String browserBaseUrl) {
		var props = new AdcheckProperties(null, PUBLIC, null,
				new AdcheckProperties.Crypto(null, 1, null), null, null, null, null, null);
		return new SignedUrls(props, browserBaseUrl);
	}

	private static void request(String host, String forwardedHost) {
		var request = new MockHttpServletRequest();
		request.setServerName(host);
		if (forwardedHost != null) request.addHeader("X-Forwarded-Host", forwardedHost);
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
	}

	private static void assertBase(String url, String base) {
		assertThat(url).startsWith(base + "/api/public/files/" + PATH + "?exp=");
	}
}
