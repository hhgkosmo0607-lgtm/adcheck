package app.briefly.publishing.adapter.out.instagram;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.platform.config.BrieflyProperties;
import app.briefly.publishing.application.port.InstagramException;
import app.briefly.publishing.application.port.InstagramGateway;

/**
	* Instagram API (인스타그램 로그인 방식). 페이스북 로그인·페이지는 쓰지 않는다.
	* 요청 권한은 두 개만: 기본 정보 읽기, 콘텐츠 게시.
	* 토큰 값은 예외 메시지·로그에 넣지 않는다.
	*/
@Component
public class InstagramClient implements InstagramGateway {

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(InstagramClient.class);

	private final RestClient http;
	private final BrieflyProperties.Instagram props;
	private final JsonMapper mapper;

	public InstagramClient(RestClient.Builder builder, BrieflyProperties props, JsonMapper mapper) {
		// 응답이 멈추면 작업 처리 전체가 멈추므로 시간 제한을 둔다
		var factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
		factory.setReadTimeout(Duration.ofSeconds(60));
		this.http = builder.clone().requestFactory(factory).build();
		this.props = props.instagram();
		this.mapper = mapper;
	}

	public boolean configured() {
		return props.appId() != null && !props.appId().isBlank() && props.appSecret() != null
				&& !props.appSecret().isBlank();
	}

	public String authorizeUrl(String state) {
		return UriComponentsBuilder.fromUriString("https://www.instagram.com/oauth/authorize")
				.queryParam("client_id", props.appId())
				.queryParam("redirect_uri", props.redirectUri())
				.queryParam("response_type", "code")
				.queryParam("scope", String.join(",", SCOPES))
				.queryParam("state", state)
				.encode().build().toUriString();
	}

	/** 일회용 코드 → 단기 토큰(약 1시간) */
	public ShortToken exchangeCode(String code) {
		var form = new LinkedMultiValueMap<String, String>();
		form.add("client_id", props.appId());
		form.add("client_secret", props.appSecret());
		form.add("grant_type", "authorization_code");
		form.add("redirect_uri", props.redirectUri());
		form.add("code", code);
		JsonNode res = call(() -> http.post().uri("https://api.instagram.com/oauth/access_token")
				.contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED).body(form)
				.retrieve().body(JsonNode.class));
		JsonNode d = res.has("data") ? res.path("data").path(0) : res;
		var perms = new ArrayList<String>();
		JsonNode p = d.path("permissions");
		if (p.isArray()) p.forEach(n -> perms.add(n.asString()));
		else if (p.isString()) perms.addAll(List.of(p.asString().split(",")));
		return new ShortToken(d.path("access_token").asString(), d.path("user_id").asString(), perms);
	}

	/** 단기 토큰 → 장기 토큰(약 60일) */
	public LongToken exchangeLongLived(String shortToken) {
		String uri = UriComponentsBuilder.fromUriString(props.graphUrl() + "/access_token")
				.queryParam("grant_type", "ig_exchange_token")
				.queryParam("client_secret", props.appSecret())
				.queryParam("access_token", shortToken)
				.encode().build().toUriString();
		JsonNode res = call(() -> http.get().uri(java.net.URI.create(uri)).retrieve().body(JsonNode.class));
		return new LongToken(res.path("access_token").asString(), res.path("expires_in").asLong(60L * 24 * 3600));
	}

	public Profile me(String token) {
		JsonNode res = get("/me", token, "fields", "user_id,username,profile_picture_url,account_type");
		return new Profile(res.path("user_id").asString(res.path("id").asString()), res.path("username").asString(),
				res.path("profile_picture_url").asString(null), res.path("account_type").asString(null));
	}

	/** 캐러셀 게시: 카드별 업로드 → 캐러셀 묶음 생성 → 처리 완료 확인 → 게시. */
	public String publishCarousel(String igUserId, String token, List<String> imageUrls, String caption, List<String> altTexts) {
		var children = new ArrayList<String>();
		for (int i = 0; i < imageUrls.size(); i++) {
			String altText = i < altTexts.size() ? altTexts.get(i) : "";
			String[] params = altText == null || altText.isBlank()
					? new String[] { "image_url", imageUrls.get(i), "is_carousel_item", "true" }
					: new String[] { "image_url", imageUrls.get(i), "is_carousel_item", "true", "alt_text", altText };
			children.add(post("/" + igUserId + "/media", token, params).path("id").asString());
		}
		for (String child : children) waitFinished(child, token);
		String container = post("/" + igUserId + "/media", token, "media_type", "CAROUSEL", "children",
				String.join(",", children), "caption", caption).path("id").asString();
		waitFinished(container, token);
		return post("/" + igUserId + "/media_publish", token, "creation_id", container).path("id").asString();
	}

	@Override
	public Optional<RecentPost> findRecentPost(String igUserId, String token, String caption, Instant since) {
		JsonNode data = get("/" + igUserId + "/media", token, "fields", "id,caption,permalink,timestamp", "limit", "10").path("data");
		for (JsonNode m : data) {
			String text = m.path("caption").asString("");
			Instant at;
			try {
				at = OffsetDateTime.parse(m.path("timestamp").asString(""),
						java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ")).toInstant();
			} catch (RuntimeException e) {
				continue;
			}
			if (!at.isBefore(since) && text.strip().equals(caption.strip())) {
				return Optional.of(new RecentPost(m.path("id").asString(), m.path("permalink").asString(null)));
			}
		}
		return Optional.empty();
	}

	public String permalink(String mediaId, String token) {
		return get("/" + mediaId, token, "fields", "permalink").path("permalink").asString(null);
	}

	private void waitFinished(String containerId, String token) {
		for (int i = 0; i < 30; i++) {
			String status = get("/" + containerId, token, "fields", "status_code").path("status_code").asString("");
			if ("FINISHED".equals(status)) return;
			if ("ERROR".equals(status) || "EXPIRED".equals(status)) {
				throw new InstagramException(InstagramException.Kind.MEDIA, "인스타가 이미지를 처리하지 못했습니다 (" + status + ")");
			}
			sleep(Duration.ofSeconds(2));
		}
		throw new InstagramException(InstagramException.Kind.MEDIA, "인스타 이미지 처리가 너무 오래 걸립니다");
	}

	private JsonNode get(String path, String token, String... params) {
		var b = UriComponentsBuilder.fromUriString(props.graphUrl() + "/" + props.graphVersion() + path);
		for (int i = 0; i < params.length; i += 2) b.queryParam(params[i], params[i + 1]);
		b.queryParam("access_token", token);
		String uri = b.encode().build().toUriString();
		return call(() -> http.get().uri(java.net.URI.create(uri)).retrieve().body(JsonNode.class));
	}

	private JsonNode post(String path, String token, String... params) {
		var form = new LinkedMultiValueMap<String, String>();
		for (int i = 0; i < params.length; i += 2) form.add(params[i], params[i + 1]);
		form.add("access_token", token);
		return call(() -> http.post().uri(props.graphUrl() + "/" + props.graphVersion() + path)
				.contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED).body(form)
				.retrieve().body(JsonNode.class));
	}

	private JsonNode call(java.util.function.Supplier<JsonNode> request) {
		try {
			return request.get();
		} catch (RestClientResponseException e) {
			throw toException(e);
		} catch (ResourceAccessException e) {
			throw new InstagramException(InstagramException.Kind.NETWORK, "인스타 서버가 응답하지 않습니다");
		}
	}

	private InstagramException toException(RestClientResponseException e) {
		JsonNode err;
		try {
			err = mapper.readTree(e.getResponseBodyAsString()).path("error");
		} catch (RuntimeException parse) {
			return new InstagramException(InstagramException.Kind.OTHER, "인스타 오류 " + e.getStatusCode().value());
		}
		int code = err.path("code").asInt(0);
		int sub = err.path("error_subcode").asInt(0);
		String type = err.path("type").asString("");
		// 메시지에 토큰이 섞일 수 있어 사용자 메시지만 쓴다
		String userMsg = err.path("error_user_msg").asString(err.path("message").asString(""));
		// 원인 파악용: 코드·종류·메시지만 남긴다 (긴 토큰 모양 문자열은 가린다)
		log.warn("인스타 API 오류 status={} code={} subcode={} type={} message={}", e.getStatusCode().value(), code, sub, type,
				userMsg.replaceAll("[A-Za-z0-9_-]{40,}", "***"));
		if (userMsg.toLowerCase(Locale.ROOT).contains("api access blocked")) {
			return new InstagramException(InstagramException.Kind.APP_BLOCKED,
					"Meta가 이 서비스의 인스타 연동을 막아 둔 상태예요. 다시 눌러도 연결되지 않으니 운영자에게 알려주세요");
		}
		if (code == 190 || "OAuthException".equals(type) && code == 102) {
			return new InstagramException(InstagramException.Kind.AUTH, "인스타 연결이 만료되었습니다. 다시 연결해주세요");
		}
		// 활동 제한(스팸 방지)은 code 4로 오지만 한도와 다르다: 먼저 가려낸다
		if (sub == 2207051) {
			return new InstagramException(InstagramException.Kind.RESTRICTED,
					"인스타가 이 계정의 활동을 잠시 제한했어요. 인스타 앱에서 계정 상태를 확인한 뒤 다시 게시해 주세요");
		}
		if (code == 9 || code == 4 || sub == 2207042) {
			return new InstagramException(InstagramException.Kind.RATE_LIMIT, "인스타 게시 횟수 제한에 걸렸습니다");
		}
		if (code == 10 || code == 200) {
			return new InstagramException(InstagramException.Kind.PERMISSION, "게시 권한이 없습니다. 다시 연결해주세요");
		}
		return new InstagramException(InstagramException.Kind.OTHER,
				"인스타 오류 (" + code + (sub > 0 ? "/" + sub : "") + ") " + userMsg.replaceAll("[A-Za-z0-9_-]{40,}", "***"));
	}

	private static void sleep(Duration d) {
		try {
			Thread.sleep(d);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new InstagramException(InstagramException.Kind.OTHER, "중단됨");
		}
	}
}
