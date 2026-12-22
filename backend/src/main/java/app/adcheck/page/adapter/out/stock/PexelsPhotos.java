package app.adcheck.page.adapter.out.stock;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.page.application.port.StockPhotos;
import app.adcheck.page.domain.StockPhoto;

/** 검색 응답만 하루 동안 재사용한다. 사진 파일은 저장하지 않고 src.large 주소를 그대로 쓴다. */
public final class PexelsPhotos implements StockPhotos {
	private static final String SEARCH = "https://api.pexels.com/v1/search?orientation=landscape&per_page=20&query=";
	private static final Duration HOUR = Duration.ofHours(1);
	private static final Pattern SCENE = Pattern.compile("(?i)\\b(sunlight|sunrise|sunset|forest|trees|beach|mountains?|ocean|waves|meadow|sky|clouds?|rain|garden|snow|landscape|lake|path|park|interior|room)\\b");
	private static final Pattern UNSUITABLE = Pattern.compile("(?i)\\b(logo|brand|sign|text|advertisement|product|package|bottle|bag|shoes?|phone|portrait|model|people|person|man|woman|men|women|boy|girl|child|children|couple|family|crowd|holding|wearing)\\b");

	private record Cached(Instant until, List<StockPhoto> photos) {}

	private final String key;
	private final JsonMapper mapper;
	private final Clock clock;
	private final HttpClient client;
	private final Map<String, Cached> cache = new HashMap<>();
	private final ArrayDeque<Instant> requests = new ArrayDeque<>();
	private Instant pauseUntil = Instant.MIN;

	public PexelsPhotos(String key, JsonMapper mapper, Clock clock) {
		this(key, mapper, clock, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
	}

	PexelsPhotos(String key, JsonMapper mapper, Clock clock, HttpClient client) {
		this.key = key;
		this.mapper = mapper;
		this.clock = clock;
		this.client = client;
	}

	@Override
	public List<StockPhoto> search(String sceneQuery) {
		if (key == null || key.isBlank()) return List.of();
		var now = clock.instant();
		synchronized (this) {
			var cached = cache.get(sceneQuery);
			if (cached != null && now.isBefore(cached.until())) return cached.photos();
			while (!requests.isEmpty() && !requests.getFirst().isAfter(now.minus(HOUR))) requests.removeFirst();
			if (now.isBefore(pauseUntil) || requests.size() >= 200) return List.of();
			requests.addLast(now);
		}
		try {
			var url = URI.create(SEARCH + URLEncoder.encode(sceneQuery, StandardCharsets.UTF_8));
			var request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(4)).header("Authorization", key).GET().build();
			var response = client.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200) {
				pause(now.plus(response.statusCode() == 429 ? HOUR : Duration.ofMinutes(1)));
				return List.of();
			}
			if (response.headers().firstValueAsLong("X-Ratelimit-Remaining").orElse(-1) == 0) {
				long reset = response.headers().firstValueAsLong("X-Ratelimit-Reset").orElse(now.plus(HOUR).getEpochSecond());
				pause(Instant.ofEpochSecond(reset));
			}
			var photos = candidates(mapper.readTree(response.body()).path("photos"));
			synchronized (this) {
				cache.put(sceneQuery, new Cached(now.plus(Duration.ofDays(1)), photos));
			}
			return photos;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (IOException | RuntimeException e) {
			// 제공자 장애나 응답 형식 오류로 글 제작을 막지 않는다. 키와 응답은 기록하지 않는다.
			pause(now.plusSeconds(60));
		}
		return List.of();
	}

	private synchronized void pause(Instant until) {
		if (until.isAfter(pauseUntil)) pauseUntil = until;
	}

	private static List<StockPhoto> candidates(JsonNode photos) {
		var result = new ArrayList<StockPhoto>();
		for (var item : photos) {
			String alt = item.path("alt").asString("");
			if (!SCENE.matcher(alt).find() || UNSUITABLE.matcher(alt).find()) continue;
			String id = item.path("id").asString("");
			String name = item.path("photographer").asString("").strip();
			String author = item.path("photographer_url").asString("");
			String page = item.path("url").asString("");
			String image = item.path("src").path("large").asString("");
			if (!id.matches("[0-9]+") || name.isBlank() || name.chars().anyMatch(Character::isISOControl)
					|| !author.startsWith(StockPhoto.PEXELS_URL) || !page.startsWith(StockPhoto.PEXELS_URL + "photo/")
					|| !image.startsWith("https://images.pexels.com/photos/")) continue;
			result.add(new StockPhoto("Pexels", id, name, author, page, image, true));
		}
		return List.copyOf(result);
	}
}
