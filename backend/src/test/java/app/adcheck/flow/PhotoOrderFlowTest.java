package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.catalog.application.PhotoAnalysis;
import app.adcheck.catalog.application.port.PhotoAnalysisStore;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.SalesPageReader;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.PhotoFocus;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import app.adcheck.ad.application.port.CardPainter;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;
import app.adcheck.support.Samples;

/** 사진 순서(맨 앞이 대표)·순서 바꾸기 API·올릴 때 AI가 붙이는 종류를 실제 API 흐름으로 확인한다. */
@IntegrationTest
@Import(PhotoOrderFlowTest.FakeAi.class)
class PhotoOrderFlowTest extends ApiTest {

	/** 사진 종류 답은 시험마다 정하고(비면 실패), 나머지 단계는 데모 답. 사진 고르기 호출 수를 센다 */
	static class KindAi implements LlmClient {
		final Deque<String> kinds = new ArrayDeque<>();
		final DemoLlmClient demo = new DemoLlmClient();
		int photoCalls;

		@Override
		public synchronized LlmResult complete(LlmCall call) {
			if (call.stage() == Stage.PHOTO) photoCalls++;
			if (call.stage() != Stage.PHOTO_KIND) return demo.complete(call);
			String answer = kinds.poll();
			if (answer == null) throw new IllegalStateException("AI 응답 시간 초과");
			var r = demo.complete(call);
			return new LlmResult(answer, r.usage());
		}
	}

	@TestConfiguration
	static class FakeAi {
		@Bean
		@Primary
		KindAi kindAi() {
			return new KindAi();
		}
	}

	@Autowired
	KindAi ai;
	@MockitoBean
	CardPainter renderer;
	@Autowired
	JobWorker worker;
	@Autowired
	JdbcClient jdbc;
	@Autowired CatalogReader catalog;
	@Autowired PhotoAnalysis analysis;
	@Autowired PhotoAnalysisStore pendingPhotos;
	@Autowired BrandStore brands;
	@MockitoBean SalesPageReader salesPage;


	@BeforeEach
	void reset() {
		ai.kinds.clear();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
	}

	@Test
	void aiNamesTheKindAndFailuresStillUpload() throws Exception {
		User u = newUser();
		String product = createProduct(u, "종류");
		ai.kinds.addAll(List.of("SCENE", "detail.", "PRODUCT", "잘 모르겠어요"));
		assertThat(analyzedUpload(u, product).path("kind").asString()).isEqualTo("SCENE");
		assertThat(analyzedUpload(u, product).path("kind").asString()).isEqualTo("DETAIL");
		assertThat(analyzedUpload(u, product).path("kind").asString()).isEqualTo("PRODUCT");
		// 이상한 답: 기본 규칙 (사용 장면 1·디테일 1 → 사용 장면)
		assertThat(analyzedUpload(u, product).path("kind").asString()).isEqualTo("SCENE");
		// AI 실패: 올리기는 성공하고 기본 규칙 (사용 장면 2·디테일 1 → 디테일)
		assertThat(analyzedUpload(u, product).path("kind").asString()).isEqualTo("DETAIL");
		// 사용량: 답을 받은 4번은 기록, 답을 못 받은 실패는 남길 사용량이 없다
		JsonNode usage = json(getAs(u, "/api/me/ai-usage"));
		assertThat(usage.findValuesAsString("stage")).containsOnly("PHOTO_KIND").hasSize(4);
		assertThat(usage.path(0).path("productId").asString()).isEqualTo(product);
	}

	@Test
	void uploadReturnsBeforeAiAndExplicitKindNeverAnalyzes() throws Exception {
		User u = newUser();
		String product = createProduct(u, "빠른 저장");
		ai.kinds.add("DETAIL");
		var uploaded = upload(u, product);
		assertThat(uploaded.path("analysisStatus").asString()).isEqualTo("PENDING");
		assertThat(uploaded.path("kind").asString()).isEqualTo("PRODUCT");
		assertThat(ai.kinds).containsExactly("DETAIL");
		String manual = upload(u, product, "SCENE");
		var user = new UserId(u.id());
		assertThat(brands.asset(user, UUID.fromString(manual)).orElseThrow().analysisStatus()).isEqualTo(Asset.AnalysisStatus.USER);
		analysis.finishPending(user, UUID.fromString(product));
		assertThat(ai.kinds).isEmpty();
		assertThat(brands.asset(user, UUID.fromString(manual)).orElseThrow().kind()).isEqualTo(Asset.Kind.SCENE);
	}

	@Test
	void lateAiResultCannotOverwriteUserKind() throws Exception {
		User u = newUser();
		String product = createProduct(u, "사용자 변경");
		UUID id = UUID.fromString(upload(u, product).path("id").asString());
		var user = new UserId(u.id());
		var claimed = pendingPhotos.claim(user, id, Duration.ofMinutes(2)).orElseThrow();
		Asset before = claimed.photo();
		brands.setAssetKind(user, id, Asset.Kind.SCENE);
		pendingPhotos.complete(user, before.analyzed(Asset.Kind.DETAIL, new PhotoFocus(0.1, 0.1, 0.8, 0.8)), claimed.token());
		assertThat(brands.asset(user, id).orElseThrow()).isEqualTo(before.withUserKind(Asset.Kind.SCENE));
	}

	@Test
	void deletedPhotoHiddenProductAndDeletedAccountAreNotPending() throws Exception {
		User u = newUser();
		String product = createProduct(u, "삭제");
		var user = new UserId(u.id());
		UUID deleted = UUID.fromString(upload(u, product).path("id").asString());
		brands.deleteAsset(user, deleted);
		assertThat(pendingPhotos.pendingPhoto(user, deleted)).isEmpty();
		UUID hidden = UUID.fromString(upload(u, product).path("id").asString());
		jdbc.sql("update products set hidden_at = now() where id = cast(:id as uuid)").param("id", product).update();
		assertThat(pendingPhotos.pendingPhoto(user, hidden)).isEmpty();
		assertThat(pendingPhotos.pending(1000, Duration.ofMinutes(2))).noneMatch(p -> p.photoId().equals(hidden));
		String otherProduct = createProduct(u, "탈퇴");
		UUID accountPhoto = UUID.fromString(upload(u, otherProduct).path("id").asString());
		jdbc.sql("delete from users where id = :id").param("id", u.id()).update();
		assertThat(pendingPhotos.pendingPhoto(user, accountPhoto)).isEmpty();
		assertThat(pendingPhotos.pending(1000, Duration.ofMinutes(2))).noneMatch(p -> p.user().equals(user));
	}

	@Test
	void onlyTheAdJobFinishesPendingPhotosQuickRequestsDoNotWait() throws Exception {
		User u = newUser();
		String product = createProduct(u, "분석 기다림");
		var user = new UserId(u.id());
		UUID factPhoto = UUID.fromString(upload(u, product).path("id").asString());
		when(salesPage.read(any())).thenReturn(SalesPageReader.Result.fail("판매 링크 없음"));
		// 특징 찾기는 바로 답하는 요청이라 사진 분석을 기다리지 않는다
		postAs(u, "/api/products/{id}/fact-suggestions", Map.of(), product).andExpect(status().isOk());
		assertThat(brands.asset(user, factPhoto).orElseThrow().analysisStatus()).isEqualTo(Asset.AnalysisStatus.PENDING);
		UUID adPhoto = UUID.fromString(upload(u, product).path("id").asString());
		ai.kinds.add("DETAIL");
		ai.kinds.add("SCENE");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		// 광고 제작 작업은 시작할 때 남은 사진을 마저 분석한다
		content(u, Map.of("cardCount", 8, "productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO", "keyFactId", "fact_01"));
		assertThat(brands.asset(user, factPhoto).orElseThrow().analysisStatus()).isEqualTo(Asset.AnalysisStatus.AI);
		assertThat(brands.asset(user, adPhoto).orElseThrow().analysisStatus()).isEqualTo(Asset.AnalysisStatus.AI);
		assertThat(ai.kinds).isEmpty();
	}

	@Test
	void focusSurvivesUploadImportStorageAndAdConversion() throws Exception {
		User u = newUser();
		String product = createProduct(u, "피사체");
		String answer = "{\"kind\":\"PRODUCT\",\"focus\":{\"x\":0.25,\"y\":0.125,\"w\":0.5,\"h\":0.75}}";
		ai.kinds.add(answer);
		JsonNode uploaded = analyzedUpload(u, product);
		assertThat(uploaded.path("focus").path("x").asDouble()).isEqualTo(0.25);
		var focus = new PhotoFocus(0.25, 0.125, 0.5, 0.75);
		var user = new UserId(u.id());
		var photoId = UUID.fromString(uploaded.path("id").asString());
		assertThat(brands.asset(user, photoId).orElseThrow().focus()).isEqualTo(focus);

		String url = "https://example.com/focus.jpg";
		when(salesPage.image(url)).thenReturn(new SalesPageReader.Fetched(URI.create(url), "image/jpeg",
				Samples.photo(Color.WHITE, Color.GRAY)));
		ai.kinds.add(answer);
		JsonNode imported = json(postAs(u, "/api/products/{id}/photo-import",
				Map.of("ownPhotos", true, "urls", List.of(url)), product).andExpect(status().isOk()));
		assertThat(imported.path("failures").size()).isZero();
		assertThat(imported.path("assetIds").size()).isEqualTo(1);
		var productId = UUID.fromString(product);
		assertThat(brands.productPhotos(user, productId)).hasSize(2).allSatisfy(a -> assertThat(a.focus()).isEqualTo(focus));
		assertThat(catalog.context(user, productId).photos()).hasSize(2).allSatisfy(a -> assertThat(a.focus()).isEqualTo(focus));
		var detail = json(getAs(u, "/api/products/{id}", product));
		assertThat(detail.path("photos").path(1).path("focus").path("w").asDouble()).isEqualTo(0.5);
		var brandId = UUID.fromString(detail.path("product").path("brandId").asString());
		assertThat(catalog.materials(user, brandId, List.of(productId), List.of()).products().getFirst().assets())
				.allSatisfy(a -> assertThat(a.focus()).isEqualTo(focus));

		// 예전 호출 방식으로 올린 사진은 위치가 없다.
		String old = upload(u, product, "DETAIL");
		assertThat(brands.asset(user, UUID.fromString(old)).orElseThrow().focus()).isNull();
	}

	@Test
	void photosKeepTheirOrderAndCanBeReordered() throws Exception {
		User u = newUser();
		String product = createProduct(u, "순서");
		String a = upload(u, product, "PRODUCT"), b = upload(u, product, "SCENE"), c = upload(u, product, "DETAIL");
		assertThat(ids(getAs(u, "/api/products/{id}", product))).containsExactly(a, b, c);

		JsonNode moved = json(putAs(u, "/api/products/{id}/photos/order", Map.of("photoIds", List.of(c, a, b)), product)
				.andExpect(status().isOk()));
		assertThat(moved.path("photos").findValuesAsString("id")).containsExactly(c, a, b);
		assertThat(moved.path("photoLimit").asInt()).isEqualTo(15);
		assertThat(ids(getAs(u, "/api/products/{id}", product))).containsExactly(c, a, b);
		// 목록 썸네일도 맨 앞 사진
		String brand = moved.path("product").path("brandId").asString();
		String thumb = json(getAs(u, "/api/brands/{id}/products", brand)).path(0).path("thumbnailUrl").asString();
		assertThat(java.net.URI.create(thumb).getPath())
				.isEqualTo(java.net.URI.create(moved.path("photos").path(0).path("url").asString()).getPath());

		// 새로 올린 사진은 맨 뒤 (표지가 바뀌지 않는다)
		String d = upload(u, product, "SCENE");
		assertThat(ids(getAs(u, "/api/products/{id}", product))).containsExactly(c, a, b, d);

		// 빠진 사진·같은 사진 두 번·빈 목록은 400, 남의 사진이나 남의 제품은 404
		putAs(u, "/api/products/{id}/photos/order", Map.of("photoIds", List.of(a, b, c)), product).andExpect(status().isBadRequest());
		putAs(u, "/api/products/{id}/photos/order", Map.of("photoIds", List.of(a, a, b, c)), product).andExpect(status().isBadRequest());
		putAs(u, "/api/products/{id}/photos/order", Map.of("photoIds", List.of()), product).andExpect(status().isBadRequest());
		User other = newUser();
		String otherProduct = createProduct(other, "남의 제품");
		String otherPhoto = upload(other, otherProduct, "PRODUCT");
		putAs(u, "/api/products/{id}/photos/order", Map.of("photoIds", List.of(a, b, c, otherPhoto)), product)
				.andExpect(status().isNotFound());
		putAs(other, "/api/products/{id}/photos/order", Map.of("photoIds", List.of(c, a, b, d)), product)
				.andExpect(status().isNotFound());
		assertThat(ids(getAs(u, "/api/products/{id}", product))).containsExactly(c, a, b, d);

		// 지우면 남은 순서는 그대로
		call(u, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/products/{id}/photos/{p}", product, c))
				.andExpect(status().isNoContent());
		assertThat(ids(getAs(u, "/api/products/{id}", product))).containsExactly(a, b, d);
	}

	/** V20: 순서 칸이 없던 사진은 올린 순서(created_at)대로 번호를 받는다 */
	@Test
	void migrationNumbersOldPhotosInUploadOrder() throws Exception {
		User u = newUser();
		String product = createProduct(u, "옛 사진");
		String a = upload(u, product, "SCENE"), b = upload(u, product, "PRODUCT"), c = upload(u, product, "DETAIL");
		// 마이그레이션 전 상태로: 순서 칸은 기본값 0, 올린 시각만 다르다
		jdbc.sql("update assets set sort_order = 0 where product_id = cast(:p as uuid)").param("p", product).update();
		String sql = new ClassPathResource("db/migration/V20__photo_order.sql").getContentAsString(StandardCharsets.UTF_8);
		jdbc.sql(sql.substring(sql.indexOf("update assets"))).update();
		assertThat(ids(getAs(u, "/api/products/{id}", product))).containsExactly(a, b, c);
		assertThat(jdbc.sql("select sort_order from assets where product_id = cast(:p as uuid) order by created_at")
				.param("p", product).query(Integer.class).list()).containsExactly(0, 1, 2);
	}

	/** 맨 앞 사진이 표지: 소개형·혼합형 모두, 순서를 바꾸면 다음 광고의 표지도 바뀐다 */
	@Test
	void theFirstPhotoBecomesTheCoverAndFollowsTheOrder() throws Exception {
		User u = newUser();
		String product = createProduct(u, "표지");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		String scene = upload(u, product, "SCENE"), main = upload(u, product, "PRODUCT"), detail = upload(u, product, "DETAIL");
		var intro = Map.of("cardCount", 8, "productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO", "keyFactId", "fact_01");
		// 종류가 대표(PRODUCT)인 사진이 아니라 맨 앞 사진이 표지
		assertThat(cover(u, intro)).isEqualTo(scene);

		putAs(u, "/api/products/{id}/photos/order", Map.of("photoIds", List.of(detail, scene, main)), product).andExpect(status().isOk());
		assertThat(cover(u, intro)).isEqualTo(detail);

		// 혼합형도 AI가 사진을 고르고(가짜 AI는 고르지 못해 종류 규칙으로), 표지는 맨 앞 사진
		int before = ai.photoCalls;
		var mixed = Map.of("productId", product, "goal", "PURCHASE", "genre", "GOODS", "template", "MIXED", "keyFactId", "fact_01");
		JsonNode content = content(u, mixed);
		assertThat(ai.photoCalls).isEqualTo(before + 1);
		assertThat(content.path("cards").path(0).path("photoId").asString()).isEqualTo(detail);
		var used = content.path("cards").findValuesAsString("photoId").stream().filter(s -> !s.isEmpty() && !"null".equals(s)).toList();
		assertThat(used).doesNotHaveDuplicates();
	}

	private String cover(User u, Map<String, ?> body) throws Exception {
		return content(u, body).path("cards").path(0).path("photoId").asString();
	}

	private JsonNode content(User u, Map<String, ?> body) throws Exception {
		String id = json(postAs(u, "/api/requests", body).andExpect(status().isCreated())).path("id").asString();
		while (worker.runOnce()) {
		}
		JsonNode content = json(getAs(u, "/api/requests/{id}", id)).path("content");
		assertThat(content.isMissingNode()).isFalse();
		return content;
	}

	private List<String> ids(org.springframework.test.web.servlet.ResultActions r) throws Exception {
		return json(r).path("photos").findValuesAsString("id");
	}

	private JsonNode analyzedUpload(User u, String product) throws Exception {
		JsonNode uploaded = upload(u, product);
		assertThat(uploaded.path("analysisStatus").asString()).isEqualTo("PENDING");
		assertThat(uploaded.path("focus").isNull()).isTrue();
		analysis.finishPending(new UserId(u.id()), UUID.fromString(product));
		var detail = json(getAs(u, "/api/products/{id}", product));
		return detail.path("photos").path(detail.path("photos").size() - 1);
	}

	private JsonNode upload(User u, String product) throws Exception {
		return json(call(u, multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Samples.photo(Color.WHITE, Color.GRAY))))
				.andExpect(status().isCreated()));
	}

	private String upload(User u, String product, String kind) throws Exception {
		return json(call(u, multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Samples.photo(Color.WHITE, Color.GRAY)))
				.param("kind", kind)).andExpect(status().isCreated())).path("id").asString();
	}
}
