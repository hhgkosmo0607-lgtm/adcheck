package app.adcheck.page.adapter.out.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class PexelsPhotosTest {
	private final HttpClient client = mock(HttpClient.class);
	private final Clock clock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
	private final JsonMapper mapper = JsonMapper.builder().build();
	private final PexelsPhotos photos = new PexelsPhotos("test-only", mapper, clock, client);

	@Test
	void noKeyNoRequest() {
		assertThat(new PexelsPhotos("  ", mapper, clock, client).search("summer sky")).isEmpty();
		assertThat(new PexelsPhotos(null, mapper, clock, client).search("summer sky")).isEmpty();
		verifyNoInteractions(client);
	}

	@Test
	void usesTheApiHeaderAndReturnedUrlsAndHonorsTheMonthlyReset() throws Exception {
		var response = respond(200);
		when(response.headers()).thenReturn(HttpHeaders.of(Map.of("X-Ratelimit-Remaining", List.of("0"),
				"X-Ratelimit-Reset", List.of("90000")), (k, v) -> true));
		String photo = """
				{"id":7,"photographer":"A","photographer_url":"https://www.pexels.com/@a","url":"https://www.pexels.com/photo/7/",
				"src":{"large":"https://images.pexels.com/photos/7/a.jpg"},"alt":"Sunset in the mountains"}
				""";
		when(response.body()).thenReturn("{\"photos\":[" + photo.replace("Sunset", "Woman holding product") + ","
				+ photo.replace("images.pexels.com", "example.org") + "," + photo + "]}");
		var found = photos.search("misty mountains");
		assertThat(found).singleElement().satisfies(s -> {
			assertThat(s.providerPhotoId()).isEqualTo("7");
			assertThat(s.photographer()).isEqualTo("A");
			assertThat(s.imageUrl()).isEqualTo("https://images.pexels.com/photos/7/a.jpg");
		});
		assertThat(photos.search("misty mountains")).isEqualTo(found);
		assertThat(photos.search("summer sky")).isEmpty();
		var captor = ArgumentCaptor.forClass(HttpRequest.class);
		verify(client).send(captor.capture(), any());
		assertThat(captor.getValue().uri().toString()).startsWith("https://api.pexels.com/v1/search?").contains("query=misty+mountains").doesNotContain("test-only");
		assertThat(captor.getValue().headers().firstValue("Authorization")).contains("test-only");
	}

	@Test
	void rateLimitedResponseStopsFurtherSearches() throws Exception {
		respond(429);
		assertThat(photos.search("summer sky")).isEmpty();
		assertThat(photos.search("quiet beach")).isEmpty();
		verify(client).send(any(), any());
	}

	@SuppressWarnings("unchecked")
	private HttpResponse<String> respond(int status) throws Exception {
		HttpResponse<String> response = mock(HttpResponse.class);
		when(response.statusCode()).thenReturn(status);
		when(client.<String>send(any(), any())).thenReturn(response);
		return response;
	}
}
