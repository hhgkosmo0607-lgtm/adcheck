package app.adcheck.publishing.application;

import app.adcheck.publishing.domain.*;
import app.adcheck.publishing.application.*;
import app.adcheck.publishing.adapter.out.instagram.InstagramClient;
import app.adcheck.publishing.application.port.InstagramException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.notification.application.port.PushSender;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.ad.application.port.CardPainter;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;

/** 3단계: 인스타 연결(토큰 암호화 저장) → 즉시 게시, 만료·짝 불일치·미확인 시 게시 차단. 인스타 API는 가짜. */
@IntegrationTest
@Import(InstagramFlowTest.FakeAi.class)
class InstagramFlowTest extends ApiTest {

	@TestConfiguration
	static class FakeAi {
		@Bean
		@Primary
		LlmClient demoLlm() {
			return new DemoLlmClient();
		}
	}

	@MockitoBean
	CardPainter renderer;

	@MockitoBean
	InstagramClient ig;

	@MockitoBean
	PushSender push;

	@Autowired
	JobWorker worker;

	@Autowired
	JdbcClient jdbc;

	User u;
	String brand;
	String product;

	@BeforeEach
	void setUp() throws Exception {
		when(renderer.render(any())).thenAnswer(inv -> ((RenderInput) inv.getArgument(0)).copy().cards().stream()
				.map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList());
		when(ig.configured()).thenReturn(true);
		when(ig.authorizeUrl(anyString())).thenAnswer(inv -> "https://www.instagram.com/oauth/authorize?state=" + inv.getArgument(0));
		when(ig.exchangeCode("good-code")).thenReturn(new InstagramClient.ShortToken("short-token", "17840001",
				InstagramClient.SCOPES));
		when(ig.exchangeLongLived("short-token")).thenReturn(new InstagramClient.LongToken("IGAA-long-lived-secret-9876", 5184000));
		when(ig.me("IGAA-long-lived-secret-9876")).thenReturn(new InstagramClient.Profile("17840001", "ongiro.official",
				"https://cdn.example/p.jpg", "BUSINESS"));
		when(push.enabled()).thenReturn(true);
		when(push.send(anyString(), any())).thenReturn(PushSender.Result.SENT);
		u = newUser();
		postAs(u, "/api/devices", Map.of("platform", "ANDROID", "token", "phone-" + u.id())).andExpect(status().isNoContent());
		product = createProduct(u, "온기로");
		brand = json(getAs(u, "/api/brands")).path(0).path("id").asString();
		addFact(u, product, "보온 12시간", "자체 시험 결과");
	}

	@Test
	void connectStoresEncryptedTokenAndShowsOnlyProfile() throws Exception {
		JsonNode acc = connect("good-code");
		assertThat(acc.path("username").asString()).isEqualTo("ongiro.official");
		assertThat(acc.path("status").asString()).isEqualTo("CONNECTED");
		assertThat(acc.toString()).doesNotContain("IGAA", "secret", "token");

		String stored = jdbc.sql("select token_encrypted from ig_accounts where brand_id = :b")
				.param("b", UUID.fromString(brand)).query(String.class).single();
		assertThat(stored).doesNotContain("IGAA").isNotBlank();
		assertThat(jdbc.sql("select count(*) from connection_events where event = 'CONNECTED' and user_id = :u")
				.param("u", u.id()).query(Integer.class).single()).isEqualTo(1);
	}

	@Test
	void stateIsSingleUseAndForeignStateIsRejected() throws Exception {
		String state = startConnect();
		mvc.perform(get("/api/public/instagram/callback").param("code", "good-code").param("state", state))
				.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("result=ok")));
		// 같은 state 재사용 → 거절
		mvc.perform(get("/api/public/instagram/callback").param("code", "good-code").param("state", state))
				.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("result=error")));
		mvc.perform(get("/api/public/instagram/callback").param("code", "good-code").param("state", "made-up"))
				.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("result=error")));
	}

	/** 앱에서 연결을 시작하면 끝난 뒤 앱 주소로 돌아간다 (성공·취소 모두). 앱 주소는 서버 설정에서만 정하고, 요청은 WEB·APP만 고른다 */
	@Test
	void connectStartedFromAppReturnsToApp() throws Exception {
		String ok = startConnect("APP");
		mvc.perform(get("/api/public/instagram/callback").param("code", "good-code").param("state", ok))
				.andExpect(status().isFound())
				.andExpect(header().string("Location",
						org.hamcrest.Matchers.startsWith("adcheck://instagram/connected?result=ok&brandId=" + brand)));
		String cancelled = startConnect("APP");
		mvc.perform(get("/api/public/instagram/callback").param("error", "access_denied").param("state", cancelled))
				.andExpect(header().string("Location",
						org.hamcrest.Matchers.startsWith("adcheck://instagram/connected?result=cancelled")));
		// 웹에서 시작했으면 그대로 화면으로
		String web = startConnect();
		mvc.perform(get("/api/public/instagram/callback").param("error", "access_denied").param("state", web))
				.andExpect(header().string("Location", org.hamcrest.Matchers.allOf(
						org.hamcrest.Matchers.containsString("/instagram/connected?result=cancelled"),
						org.hamcrest.Matchers.not(org.hamcrest.Matchers.startsWith("adcheck://")))));
		// 정해 둔 값(WEB·APP)이 아니면 거절: 요청으로 돌아갈 주소를 정할 수 없다
		call(u, post("/api/brands/{id}/instagram/connect", brand).param("returnTo", "https://evil.example"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void personalAccountIsRejected() throws Exception {
		when(ig.me("IGAA-long-lived-secret-9876")).thenReturn(new InstagramClient.Profile("1", "me", null, "PERSONAL"));
		String state = startConnect();
		mvc.perform(get("/api/public/instagram/callback").param("code", "good-code").param("state", state))
				.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("result=error")));
		getAs(u, "/api/brands/{id}/instagram", brand).andExpect(status().isNoContent());
	}

	@Test
	void publishesCarouselWithPromotionLabel() throws Exception {
		JsonNode acc = connect("good-code");
		putAs(u, "/api/brands/{id}/instagram/nature", Map.of("nature", "PROMOTION"), brand).andExpect(status().isNoContent());
		JsonNode content = makeContent();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList())).thenReturn("media-1");
		when(ig.permalink("media-1", "IGAA-long-lived-secret-9876")).thenReturn("https://instagram.com/p/abc");

		postAs(u, "/api/contents/{id}/publish", Map.of("igAccountId", acc.path("id").asString()),
				content.path("id").asString()).andExpect(status().isAccepted());
		drain();

		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<String>> urls = ArgumentCaptor.forClass(List.class);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<String>> altTexts = ArgumentCaptor.forClass(List.class);
		ArgumentCaptor<String> caption = ArgumentCaptor.forClass(String.class);
		verify(ig).publishCarousel(eq("17840001"), eq("IGAA-long-lived-secret-9876"), urls.capture(), caption.capture(), altTexts.capture());
		assertThat(urls.getValue()).hasSize(8).allMatch(s -> s.contains("/api/public/files/") && s.contains("sig="));
		assertThat(caption.getValue()).startsWith("광고\n");
		assertThat(altTexts.getValue()).hasSize(urls.getValue().size());
		assertThat(altTexts.getValue().getFirst()).isNotBlank();

		JsonNode posts = json(getAs(u, "/api/contents/{id}/posts", content.path("id").asString()));
		assertThat(posts.path(0).path("status").asString()).isEqualTo("PUBLISHED");
		assertThat(posts.path(0).path("permalink").asString()).isEqualTo("https://instagram.com/p/abc");
		// 폰 알림: 게시 완료
		verify(push).send(eq("phone-" + u.id()), org.mockito.ArgumentMatchers.argThat(p -> "POST_DONE".equals(p.data().get("type"))));
	}

	@Test
	void publishIsBlockedForWrongPairExpiredOrUnconfirmed() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		String contentId = content.path("id").asString();

		// 짝이 다른 계정
		postAs(u, "/api/contents/{id}/publish", Map.of("igAccountId", UUID.randomUUID().toString()), contentId)
				.andExpect(status().isConflict());
		// 만료
		jdbc.sql("update ig_accounts set expires_at = now() - interval '1 day' where brand_id = :b")
				.param("b", UUID.fromString(brand)).update();
		postAs(u, "/api/contents/{id}/publish", Map.of("igAccountId", acc.path("id").asString()), contentId)
				.andExpect(status().isConflict());
		assertThat(json(getAs(u, "/api/brands/{id}/instagram", brand)).path("status").asString()).isEqualTo("EXPIRED");
		// 다른 사용자
		postAs(newUser(), "/api/contents/{id}/publish", Map.of("igAccountId", acc.path("id").asString()), contentId)
				.andExpect(status().isNotFound());
		verify(ig, never()).publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList());
	}

	@Test
	void invalidTokenDuringPublishMarksAccountExpired() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new InstagramException(InstagramException.Kind.AUTH, "만료"));
		postAs(u, "/api/contents/{id}/publish", Map.of("igAccountId", acc.path("id").asString()),
				content.path("id").asString()).andExpect(status().isAccepted());
		drain();
		assertThat(json(getAs(u, "/api/brands/{id}/instagram", brand)).path("status").asString()).isEqualTo("EXPIRED");
		// 폰 알림: 게시 실패
		verify(push).send(eq("phone-" + u.id()), org.mockito.ArgumentMatchers.argThat(p -> "POST_FAILED".equals(p.data().get("type"))));
		assertThat(json(getAs(u, "/api/contents/{id}/posts", content.path("id").asString())).path(0).path("status")
				.asString()).isEqualTo("FAILED");
	}

	@Test
	void disconnectDeletesToken() throws Exception {
		connect("good-code");
		call(u, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/brands/{id}/instagram", brand))
				.andExpect(status().isNoContent());
		assertThat(jdbc.sql("select token_encrypted from ig_accounts where brand_id = :b")
				.param("b", UUID.fromString(brand)).query(String.class).optional()).isEmpty();
		getAs(u, "/api/brands/{id}/instagram", brand).andExpect(status().isNoContent());
	}

	/** 대기열은 모든 테스트가 같이 쓰므로, 남은 작업까지 전부 처리한다 */
	private void drain() {
		while (worker.runOnce()) {
		}
	}

	private String startConnect() throws Exception {
		String url = json(call(u, post("/api/brands/{id}/instagram/connect", brand))).path("url").asString();
		return url.substring(url.indexOf("state=") + 6);
	}

	private String startConnect(String returnTo) throws Exception {
		String url = json(call(u, post("/api/brands/{id}/instagram/connect", brand).param("returnTo", returnTo)))
				.path("url").asString();
		return url.substring(url.indexOf("state=") + 6);
	}

	private JsonNode connect(String code) throws Exception {
		mvc.perform(get("/api/public/instagram/callback").param("code", code).param("state", startConnect()))
				.andExpect(status().isFound());
		return json(getAs(u, "/api/brands/{id}/instagram", brand));
	}

	/** 간편 모드 자동 게시: 기본은 꺼짐, 켜면 만들자마자 올라가고, 확인할 문장이 있으면 올리지 않는다. */
	@Test
	void autoPublishIsOffByDefaultAndOnlyPostsSafeContent() throws Exception {
		JsonNode acc = connect("good-code");
		assertThat(acc.path("autoPublish").asBoolean()).isFalse();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList())).thenReturn("media-auto");
		when(ig.permalink("media-auto", "IGAA-long-lived-secret-9876")).thenReturn("https://instagram.com/p/auto");

		// 꺼져 있으면 만들기만 한다
		JsonNode off = makeContent();
		assertThat(json(getAs(u, "/api/contents/{id}/posts", off.path("id").asString())).size()).isZero();

		putAs(u, "/api/brands/{id}/instagram/auto-publish", Map.of("enabled", true), brand).andExpect(status().isNoContent());
		assertThat(json(getAs(u, "/api/brands/{id}/instagram", brand)).path("autoPublish").asBoolean()).isTrue();
		JsonNode on = makeContent();
		drain();
		JsonNode posts = json(getAs(u, "/api/contents/{id}/posts", on.path("id").asString()));
		assertThat(posts.path(0).path("status").asString()).isEqualTo("PUBLISHED");

		// 정보형은 '일반 지식' 확인이 필요하므로 자동으로 올리지 않는다
		String info = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "INTEREST", "template", "INFO",
				"keyFactId", "fact_01"))).path("id").asString();
		drain();
		JsonNode infoContent = json(getAs(u, "/api/requests/{id}", info)).path("content");
		assertThat(infoContent.path("knowledgeConfirmed").asBoolean()).isFalse();
		assertThat(json(getAs(u, "/api/contents/{id}/posts", infoContent.path("id").asString())).size()).isZero();
		verify(ig, org.mockito.Mockito.times(1)).publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList());
	}

	/**
	 * 결과물을 저장하고 자동 게시까지 건 뒤 완료를 적기 전에 서버가 꺼져 같은 작업이 다시 돌아도, 새 결과물을 만들어 또 올리지 않는다.
	 * 전에는 다시 돈 작업이 새 결과물을 만들어 인스타에 두 번 올렸다
	 */
	@Test
	void retriedGenerateJobDoesNotPostTwice() throws Exception {
		connect("good-code");
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList())).thenReturn("media-once");
		when(ig.permalink("media-once", "IGAA-long-lived-secret-9876")).thenReturn("https://instagram.com/p/once");
		putAs(u, "/api/brands/{id}/instagram/auto-publish", Map.of("enabled", true), brand).andExpect(status().isNoContent());
		JsonNode content = makeContent();
		drain();
		UUID requestId = jdbc.sql("select request_id from contents where id = :c").param("c", UUID.fromString(content.path("id").asString()))
				.query(UUID.class).single();
		// 완료를 적기 전에 멈춘 것처럼 되돌려 다시 돌린다
		jdbc.sql("""
				update jobs set status = 'QUEUED', run_after = now()
				where user_id = :u and kind = 'GENERATE' and request_id = :r
				""").param("u", u.id()).param("r", requestId).update();
		drain();
		assertThat(jdbc.sql("select count(*) from contents where request_id = :r").param("r", requestId).query(Integer.class).single())
				.isEqualTo(1);
		verify(ig, org.mockito.Mockito.times(1)).publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList());
	}

	/**
	 * 자동 게시가 인스타에는 올라갔는데 응답이 끊겨 실패로 적힌 뒤 같은 작업이 다시 돌아도, 다시 올리지 않는다.
	 * 전에는 실패한 게시를 중복 검사에서 빼서 다시 돈 작업이 한 번 더 올렸다 (다시 올릴지는 사용자가 정한다)
	 */
	@Test
	void retriedGenerateJobDoesNotRepostAfterAnUnknownResult() throws Exception {
		connect("good-code");
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new InstagramException(InstagramException.Kind.NETWORK, "응답 없음"));
		putAs(u, "/api/brands/{id}/instagram/auto-publish", Map.of("enabled", true), brand).andExpect(status().isNoContent());
		JsonNode content = makeContent();
		drain();
		JsonNode post = json(getAs(u, "/api/contents/{id}/posts", content.path("id").asString())).path(0);
		assertThat(post.path("status").asString()).isEqualTo("FAILED");
		UUID requestId = jdbc.sql("select request_id from contents where id = :c").param("c", UUID.fromString(content.path("id").asString()))
				.query(UUID.class).single();
		jdbc.sql("""
				update jobs set status = 'QUEUED', run_after = now()
				where user_id = :u and kind = 'GENERATE' and request_id = :r
				""").param("u", u.id()).param("r", requestId).update();
		drain();
		verify(ig, org.mockito.Mockito.times(1)).publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList());
		assertThat(json(getAs(u, "/api/contents/{id}/posts", content.path("id").asString())).size()).isEqualTo(1);
	}

	/**
	 * 마지막 시도에서 결과물을 저장한 직후 서버가 꺼진 작업은, 회수할 때 실패(환급)가 아니라 완료로 끝난다.
	 * 전에는 시도 횟수를 다 쓴 작업을 결과물을 보지 않고 실패로 끝내, 광고와 환급이 함께 남았다
	 */
	@Test
	void reclaimedLastAttemptThatSavedItsAdEndsDone() throws Exception {
		JsonNode content = makeContent();
		UUID requestId = jdbc.sql("select request_id from contents where id = :c").param("c", UUID.fromString(content.path("id").asString()))
				.query(UUID.class).single();
		UUID jobId = jdbc.sql("""
				update jobs set status = 'RUNNING', attempts = max_attempts, locked_at = now() - interval '10 minutes'
				where user_id = :u and kind = 'GENERATE' and request_id = :r returning id
				""").param("u", u.id()).param("r", requestId).query(UUID.class).single();
		worker.recover();
		assertThat(jdbc.sql("select status from jobs where id = :id").param("id", jobId).query(String.class).single()).isEqualTo("DONE");
	}

	// ---- 검토에서 나온 문제들 ----

	@Test
	void unexpectedErrorDuringPublishIsNotRetriedAndPostIsFailed() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new IllegalStateException("뭔가 깨짐"));
		publish(acc, content).andExpect(status().isAccepted());
		drain();
		// 이미 올라갔을 수 있으므로 다시 시도하지 않는다
		verify(ig, org.mockito.Mockito.times(1)).publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList());
		JsonNode post = json(getAs(u, "/api/contents/{id}/posts", content.path("id").asString())).path(0);
		assertThat(post.path("status").asString()).isEqualTo("FAILED");
		assertThat(post.path("error").asString()).isEqualTo(PublishHandler.UNKNOWN_RESULT);
	}

	@Test
	void networkErrorDuringPublishAsksUserToCheckInstagram() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new InstagramException(InstagramException.Kind.NETWORK, "응답 없음"));
		publish(acc, content);
		drain();
		JsonNode post = json(getAs(u, "/api/contents/{id}/posts", content.path("id").asString())).path(0);
		assertThat(post.path("error").asString()).isEqualTo(PublishHandler.UNKNOWN_RESULT);
		// 계정 상태는 그대로 (토큰 문제가 아님)
		assertThat(json(getAs(u, "/api/brands/{id}/instagram", brand)).path("status").asString()).isEqualTo("CONNECTED");
	}

	@Test
	void sameContentCannotBePublishedTwiceButCanRetryAfterFailure() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		publish(acc, content).andExpect(status().isAccepted());
		publish(acc, content).andExpect(status().isConflict()); // 진행 중

		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new InstagramException(InstagramException.Kind.MEDIA, "처리 실패"));
		drain();
		publish(acc, content).andExpect(status().isAccepted()); // 실패한 뒤에는 다시 게시 가능

		org.mockito.Mockito.reset(ig);
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList())).thenReturn("media-2");
		drain();
		publish(acc, content).andExpect(status().isConflict()); // 게시 완료 후에는 막힘
	}

	/** 인스타가 게시물은 올려 놓고 '활동 제한' 오류로 답한 경우 (2026-10-15 실제): 다시 올리지 않고 게시됨으로 */
	@Test
	void restrictedButAlreadyPostedIsMarkedPublishedNotRetried() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		String contentId = content.path("id").asString();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new InstagramException(InstagramException.Kind.RESTRICTED, "활동 제한"));
		when(ig.findRecentPost(anyString(), anyString(), anyString(), any()))
				.thenReturn(java.util.Optional.of(new InstagramClient.RecentPost("media-r", "https://instagram.com/p/r")));
		publish(acc, content).andExpect(status().isAccepted());
		drain();
		JsonNode post = json(getAs(u, "/api/contents/{id}/posts", contentId)).path(0);
		assertThat(post.path("status").asString()).isEqualTo("PUBLISHED");
		assertThat(post.path("permalink").asString()).isEqualTo("https://instagram.com/p/r");
		verify(ig, org.mockito.Mockito.times(1)).publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList());
	}

	/** 활동 제한이고 실제로 올라가지 않았으면: 한도처럼 미루지 않고 실패, 계정 상태를 확인하라고 안내 */
	@Test
	void restrictedAndNotPostedFailsWithoutDeferring() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		String contentId = content.path("id").asString();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new InstagramException(InstagramException.Kind.RESTRICTED,
						"인스타가 이 계정의 활동을 잠시 제한했어요. 인스타 앱에서 계정 상태를 확인한 뒤 다시 게시해 주세요"));
		publish(acc, content).andExpect(status().isAccepted());
		drain();
		JsonNode post = json(getAs(u, "/api/contents/{id}/posts", contentId)).path(0);
		assertThat(post.path("status").asString()).isEqualTo("FAILED");
		assertThat(post.path("scheduledAt").isNull()).isTrue();
		assertThat(post.path("error").asString()).contains("활동을 잠시 제한");
	}

	@Test
	void rateLimitedPublishIsDeferredAndRetriedLater() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		String contentId = content.path("id").asString();
		when(ig.publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList()))
				.thenThrow(new InstagramException(InstagramException.Kind.RATE_LIMIT, "한도"))
				.thenReturn("media-3");
		publish(acc, content).andExpect(status().isAccepted());
		drain();

		// 실패가 아니라 진행 중으로 남고, 다시 시도할 시각과 이유가 보인다
		JsonNode post = json(getAs(u, "/api/contents/{id}/posts", contentId)).path(0);
		assertThat(post.path("status").asString()).isEqualTo("QUEUED");
		assertThat(post.path("scheduledAt").isNull()).isFalse();
		assertThat(post.path("error").asString()).contains("한도");
		publish(acc, content).andExpect(status().isConflict()); // 미뤄진 동안 또 게시할 수 없다
		var job = jdbc.sql("select attempts, payload->>'deferrals' from jobs where user_id = :u and kind = 'PUBLISH'")
				.param("u", u.id()).query((rs, i) -> List.of(rs.getInt(1), rs.getString(2))).single();
		assertThat(job).containsExactly(0, "1"); // 시도 횟수는 쓰지 않는다

		// 한 시간이 지났다고 치고 다시 처리하면 올라간다
		jdbc.sql("update jobs set run_after = now() where user_id = :u and kind = 'PUBLISH'").param("u", u.id()).update();
		drain();
		post = json(getAs(u, "/api/contents/{id}/posts", contentId)).path(0);
		assertThat(post.path("status").asString()).isEqualTo("PUBLISHED");
		assertThat(post.path("error").isNull()).isTrue();
	}

	@Test
	void stalePublishJobIsFailedNotRequeuedButStaleGenerateIsRequeued() throws Exception {
		JsonNode acc = connect("good-code");
		JsonNode content = makeContent();
		publish(acc, content).andExpect(status().isAccepted());
		// 게시 작업을 처리하던 서버가 죽은 상황: RUNNING인 채로 생존 신호가 끊김
		jdbc.sql("""
				update jobs set status = 'RUNNING', locked_at = now() - interval '1 hour'
				where user_id = :u and kind = 'PUBLISH'
				""").param("u", u.id()).update();
		String requestId = jdbc.sql("select request_id from contents where id = :c")
				.param("c", UUID.fromString(content.path("id").asString())).query(UUID.class).single().toString();
		postAs(u, "/api/requests/{id}/regenerate", Map.of(), requestId);
		jdbc.sql("""
				update jobs set status = 'RUNNING', locked_at = now() - interval '1 hour'
				where user_id = :u and kind = 'GENERATE' and status = 'QUEUED'
				""").param("u", u.id()).update();

		worker.recover();

		assertThat(jdbc.sql("select status from jobs where user_id = :u and kind = 'PUBLISH'").param("u", u.id())
				.query(String.class).single()).isEqualTo("FAILED");
		assertThat(json(getAs(u, "/api/contents/{id}/posts", content.path("id").asString())).path(0).path("status")
				.asString()).isEqualTo("FAILED");
		assertThat(jdbc.sql("""
				select status from jobs where user_id = :u and kind = 'GENERATE' order by created_at desc limit 1
				""").param("u", u.id()).query(String.class).single()).isEqualTo("QUEUED");
		verify(ig, never()).publishCarousel(anyString(), anyString(), anyList(), anyString(), anyList());
	}

	@Test
	void connectionWithoutPublishPermissionIsRejected() throws Exception {
		when(ig.exchangeCode("no-publish")).thenReturn(new InstagramClient.ShortToken("short-token", "17840001",
				List.of("instagram_business_basic")));
		mvc.perform(get("/api/public/instagram/callback").param("code", "no-publish").param("state", startConnect()))
				.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("result=error")));
		when(ig.exchangeCode("no-list")).thenReturn(new InstagramClient.ShortToken("short-token", "17840001", List.of()));
		mvc.perform(get("/api/public/instagram/callback").param("code", "no-list").param("state", startConnect()))
				.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("result=error")));
		getAs(u, "/api/brands/{id}/instagram", brand).andExpect(status().isNoContent());
	}

	@Test
	void unexpectedCallbackErrorStillRedirectsToWeb() throws Exception {
		when(ig.exchangeCode("boom")).thenThrow(new IllegalStateException("설정 누락"));
		mvc.perform(get("/api/public/instagram/callback").param("code", "boom").param("state", startConnect()))
				.andExpect(status().isFound())
				.andExpect(header().string("Location", org.hamcrest.Matchers.startsWith("http://localhost:3000/instagram/connected")))
				.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("result=error")));
	}

	private org.springframework.test.web.servlet.ResultActions publish(JsonNode acc, JsonNode content) throws Exception {
		return postAs(u, "/api/contents/{id}/publish", Map.of("igAccountId", acc.path("id").asString()),
				content.path("id").asString());
	}

	private JsonNode makeContent() throws Exception {
		for (String fact : List.of("무게 280g", "식기세척기 사용 가능", "넉넉한 손잡이", "뚜껑 분리 가능", "넓은 입구", "실리콘 패킹"))
			addFact(u, product, fact, "제품 설명서");
		String id = json(postAs(u, "/api/requests", Map.of("cardCount", 8, "productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString();
		drain();
		return json(getAs(u, "/api/requests/{id}", id)).path("content");
	}
}
