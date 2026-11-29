package app.adcheck.publishing.adapter.out.instagram;

import app.adcheck.publishing.domain.*;
import app.adcheck.publishing.application.*;
import app.adcheck.publishing.adapter.out.instagram.InstagramClient;
import app.adcheck.publishing.application.port.InstagramException;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.platform.config.AdcheckProperties;

/** 로컬 가짜 서버로 카드별 대체 텍스트와 캐러셀 게시 요청을 확인한다. */
class InstagramClientTest {

	private HttpServer server;
	private final List<Map<String, String>> forms = new CopyOnWriteArrayList<>();

	@AfterEach
	void stop() {
		if (server != null) server.stop(0);
	}

	@Test
	void sendsAltTextOnlyOnEachNonblankCarouselItem() throws Exception {
		var client = client();
		assertThat(client.publishCarousel("user", "test-token", List.of("https://example.test/1.jpg",
				"https://example.test/2.jpg", "https://example.test/3.jpg", "https://example.test/4.jpg",
				"https://example.test/5.jpg"), "캡션", List.of("제목 부제 본문", "", "  ", "둘째 설명 & 한글"))).isEqualTo("published");
		assertThat(forms).hasSize(7);
		assertThat(forms.get(0)).containsEntry("alt_text", "제목 부제 본문")
				.containsEntry("image_url", "https://example.test/1.jpg").containsEntry("is_carousel_item", "true");
		assertThat(forms.get(1)).doesNotContainKey("alt_text");
		assertThat(forms.get(2)).doesNotContainKey("alt_text");
		assertThat(forms.get(3)).containsEntry("alt_text", "둘째 설명 & 한글")
				.containsEntry("image_url", "https://example.test/4.jpg");
		assertThat(forms.get(4)).doesNotContainKey("alt_text");
		assertThat(forms.get(5)).containsEntry("media_type", "CAROUSEL").containsEntry("caption", "캡션")
				.containsEntry("children", "item1,item2,item3,item4,item5").doesNotContainKey("alt_text");
		assertThat(forms.get(6)).containsEntry("creation_id", "carousel").doesNotContainKey("alt_text");
	}

	@Test
	void sendsTruncatedAltTextWithoutChangingIt() throws Exception {
		var content = new Content(null, null, 1, null,
				new CopyResult(null, List.of(new CardCopy(1, null, null,
						List.of(new SlotCopy("title", "😀".repeat(1001), List.of(), false)))), "", List.of()),
				List.of("card.jpg"), true, List.of(), null, null, Content.Origin.GENERATE, null, null, null);
		client().publishCarousel("user", "test-token", List.of("https://example.test/1.jpg"), "",
				PublishText.altTexts(content));
		assertThat(forms.getFirst()).containsEntry("alt_text", "😀".repeat(999) + "…");
	}

	/** 인스타가 '활동 제한'(code 4 / subcode 2207051)으로 답하면 한도가 아니라 활동 제한으로 읽는다 (2026-10-15 실제 응답) */
	@Test
	void actionRestrictedIsNotMistakenForRateLimit() throws Exception {
		var client = stub(403, "{\"error\":{\"message\":\"Instagram은 커뮤니티를 보호하기 위해 특정 활동을 제한합니다.\","
				+ "\"type\":\"OAuthException\",\"code\":4,\"error_subcode\":2207051}}");
		var e = org.assertj.core.api.Assertions.catchThrowableOfType(InstagramException.class,
				() -> client.publishCarousel("user", "t", List.of("https://example.test/1.jpg"), "캡션", List.of()));
		assertThat(e.kind()).isEqualTo(InstagramException.Kind.RESTRICTED);
		assertThat(e.getMessage()).contains("활동을 잠시 제한");
		// 같은 code 4라도 subcode가 다르면 지금처럼 한도
		var limited = stub(400, "{\"error\":{\"message\":\"limit\",\"type\":\"OAuthException\",\"code\":4}}");
		var e2 = org.assertj.core.api.Assertions.catchThrowableOfType(InstagramException.class,
				() -> limited.publishCarousel("user", "t", List.of("https://example.test/1.jpg"), "캡션", List.of()));
		assertThat(e2.kind()).isEqualTo(InstagramException.Kind.RATE_LIMIT);
	}

	/** 최근 게시물 중 캡션이 같고 기준 시각 뒤에 올라간 것만 찾는다 (인스타 시각 형식 +0000) */
	@Test
	void findsRecentPostWithSameCaption() throws Exception {
		var client = stub(200, "{\"data\":["
				+ "{\"id\":\"old\",\"caption\":\"같은 캡션\",\"permalink\":\"https://i/p/old\",\"timestamp\":\"2026-10-15T05:00:00+0000\"},"
				+ "{\"id\":\"other\",\"caption\":\"다른 캡션\",\"permalink\":\"https://i/p/x\",\"timestamp\":\"2026-10-15T06:34:50+0000\"},"
				+ "{\"id\":\"new\",\"caption\":\"같은 캡션\\n\",\"permalink\":\"https://i/p/new\",\"timestamp\":\"2026-10-15T06:34:56+0000\"}]}");
		var since = java.time.Instant.parse("2026-10-15T06:30:00Z");
		assertThat(client.findRecentPost("user", "t", "같은 캡션", since))
				.contains(new InstagramClient.RecentPost("new", "https://i/p/new"));
		assertThat(client.findRecentPost("user", "t", "없는 캡션", since)).isEmpty();
	}

	/** 모든 요청에 같은 상태·본문으로 답하는 가짜 인스타 */
	private InstagramClient stub(int status, String body) throws Exception {
		if (server != null) server.stop(0);
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v23.0/", exchange -> {
			exchange.getRequestBody().readAllBytes();
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
		server.start();
		var instagram = new AdcheckProperties.Instagram(null, null, null,
				"http://127.0.0.1:" + server.getAddress().getPort(), "v23.0", null);
		var props = new AdcheckProperties(null, null, null, null, null, null, instagram, null, null);
		return new InstagramClient(RestClient.builder(), props, JsonMapper.builder().build());
	}

	private InstagramClient client() throws Exception {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v23.0/", exchange -> {
			String response;
			if ("GET".equals(exchange.getRequestMethod())) {
				response = "{\"status_code\":\"FINISHED\"}";
			} else {
				String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
				Map<String, String> form = Stream.of(body.split("&")).map(pair -> pair.split("=", 2))
						.collect(Collectors.toMap(pair -> decode(pair[0]), pair -> decode(pair[1])));
				forms.add(form);
				String id = exchange.getRequestURI().getPath().endsWith("/media_publish") ? "published"
						: form.containsKey("media_type") ? "carousel" : "item" + forms.size();
				response = "{\"id\":\"" + id + "\"}";
			}
			byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
		server.start();
		var instagram = new AdcheckProperties.Instagram(null, null, null,
				"http://127.0.0.1:" + server.getAddress().getPort(), "v23.0", null);
		var props = new AdcheckProperties(null, null, null, null, null, null, instagram, null, null);
		return new InstagramClient(RestClient.builder(), props, JsonMapper.builder().build());
	}

	private static String decode(String value) {
		return URLDecoder.decode(value, StandardCharsets.UTF_8);
	}
}
