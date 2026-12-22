package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.ad.adapter.out.persistence.ContentRepository;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.ad.application.port.CardPainter;
import app.adcheck.shared.domain.UserId;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;
import app.adcheck.support.Samples;

/**
 * 새 광고 흐름 (가짜 AI·가짜 렌더러): 제품 만들기 → 사진 올리기 → 장점 적기 → 목적·구성·강조 고르고 만들기
 * → (빠진 것만 되묻기) → 작업 처리 → 미리보기.
 */
@IntegrationTest
@Import(RequestToPreviewFlowTest.FakeAi.class)
class RequestToPreviewFlowTest extends ApiTest {

	@Test
	void styleWarningCanBeAcceptedAndSaved() throws Exception {
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "말투 경고");
		uploadPhoto(u, product, null);
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		String requestId = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString();
		drain();
		JsonNode original = json(getAs(u, "/api/requests/{id}", requestId)).path("content");
		String contentId = original.path("id").asString();
		JsonNode rejected = json(postAs(u, "/api/contents/{id}/edit", Map.of("caption", "온기로를 만나 보세요"), contentId)
				.andExpect(status().isUnprocessableContent()));
		assertThat(rejected.path("problems").size()).isZero();
		assertThat(rejected.path("warnings").path(0).path("rule").asString()).isEqualTo("AI 티");
		assertThat(json(getAs(u, "/api/requests/{id}/versions", requestId)).size()).isEqualTo(1);
		JsonNode saved = json(postAs(u, "/api/contents/{id}/edit",
				Map.of("caption", "온기로를 만나 보세요", "acceptWarnings", true), contentId));
		assertThat(saved.path("version").asInt()).isEqualTo(2);
		assertThat(json(getAs(u, "/api/requests/{id}", requestId)).path("content").path("caption").asString())
				.isEqualTo("온기로를 만나 보세요");
	}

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

	@Autowired
	JobWorker worker;

	@Autowired
	ContentRepository contents;

	@Test
	void oneLineRequestBecomesPreview() throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> Samples.photo(Color.ORANGE, Color.BLACK)).toList();
		});

		User u = newUser();
		// 1) 새 광고 화면: 제품을 만들고, 그 자리에서 사진과 장점을 올린다
		String product = createProduct(u, "온기로");
		uploadPhoto(u, product, null);
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addFact(u, product, "무게 280g", "실측");
		addFact(u, product, "새지 않는 이중 잠금", null);

		// 2) 목적·구성·강조할 장점을 고르고 만들기 → 되묻기 없이 바로 작업 등록
		JsonNode req = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01", "text", "출근길 분위기로", "look", Map.of("creativeChoice", Map.of("version", "choice-v1", "direction", "FEATURE",
						"preferences", List.of("BIG_PHOTO", "SHORT_COPY"), "layout", "PHOTO_FIRST")))).andExpect(status().isCreated()));
		String id = req.path("id").asString();
		assertThat(fields(req)).isEmpty();
		assertThat(req.path("status").asString()).isEqualTo("QUEUED");
		assertThat(req.path("productName").asString()).isEqualTo("온기로 텀블러");
		assertThat(req.path("evidenceText").asString()).isEqualTo("자체 시험 결과");
		// 사용자가 고른 값은 (자동) 표시가 없다
		assertThat(req.path("brief").path("autoFilled").toString()).doesNotContain("GOAL", "TEMPLATE", "KEY_MESSAGE");

		// 3) 작업 처리: 기획 → 카피 → 검수 → 렌더링
		drain();
		JsonNode done = json(getAs(u, "/api/requests/{id}", id));
		assertThat(done.path("status").asString()).as(done.path("error").asString()).isEqualTo("DONE");
		JsonNode content = done.path("content");
		assertThat(content.path("version").asInt()).isEqualTo(1);
		// 장수를 고르지 않았으니 장점 3개에 맞춰 5장 (표지 + 가운데 3 + 구매 안내)
		assertThat(content.path("cards").size()).isEqualTo(5);
		assertThat(content.path("reviews").path(0).path("passed").asBoolean()).isTrue();
		assertThat(content.path("knowledgeConfirmed").asBoolean()).isTrue();
		// 가짜 AI는 사진을 고르지 않으므로 사진 종류대로: 대표 사진이 표지(1)·제품 등장(3)에
		assertThat(rendered.getFirst().cardPhotos()).containsKeys(1, 3);
		assertThat(content.path("photos").path("byAi").asBoolean()).isFalse();

		assertThat(done.path("brief").path("look").path("creativeChoice").path("direction").asString()).isEqualTo("FEATURE");
		assertThat(rendered.getFirst().options().creativeChoice().layout()).isEqualTo(app.adcheck.ad.domain.look.CreativeChoice.Layout.PHOTO_FIRST);
		// 4) 카드 이미지는 서명된 주소로 로그인 없이 열리고, 서명이 틀리면 거절된다
		URI img = URI.create(content.path("cards").path(0).path("imageUrl").asString());
		String path = img.getPath() + "?" + img.getQuery();
		byte[] jpeg = mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		assertThat(jpeg[0] & 0xff).isEqualTo(0xFF);
		mvc.perform(get(path.replaceAll("sig=[^&]+", "sig=forged"))).andExpect(status().isForbidden());

		// 5) 다운로드: 카드 5장 + 캡션
		byte[] zip = call(u, get("/api/contents/{id}/download", content.path("id").asString()))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		List<String> names = new ArrayList<>();
		try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) names.add(e.getName());
		}
		assertThat(names).hasSize(6).contains("card-01.jpg", "card-05.jpg", "caption.txt");

		// 6) 전체 다시 만들기 → 버전 2
		postAs(u, "/api/requests/{id}/regenerate", Map.of(), id).andExpect(status().isOk());
		postAs(u, "/api/requests/{id}/regenerate", Map.of(), id).andExpect(status().isConflict());
		drain();
		assertThat(json(getAs(u, "/api/requests/{id}", id)).path("content").path("version").asInt()).isEqualTo(2);
		assertThat(rendered.getLast().options().creativeChoice()).isEqualTo(rendered.getFirst().options().creativeChoice());

		// 다른 사용자는 결과물을 받을 수 없다
		call(newUser(), get("/api/contents/{id}/download", content.path("id").asString())).andExpect(status().isNotFound());
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
	void sentencesCanBeEditedOrRewrittenAsNewVersions(boolean legacyChoice) throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "고치기");
		uploadPhoto(u, product, null);
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addContentFacts(u, product);
		String id = json(postAs(u, "/api/requests", Map.of("cardCount", 8, "productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01", "look", legacyChoice ? Map.of("creativeChoice", Map.of("version", "choice-v1", "direction", "FEATURE", "preferences", List.of("FLOW"), "layout", "PHOTO_FIRST")) : Map.of()))).path("id").asString();
		drain();
		JsonNode v1 = json(getAs(u, "/api/requests/{id}", id)).path("content");
		String c1 = v1.path("id").asString();
		int titleMax = v1.path("cards").path(0).path("limits").path("title").asInt();
		assertThat(titleMax).isPositive();

		// 직접 고치기: 표지 제목과 해시태그 → 버전 2, 사진은 이전 버전 그대로
		rendered.clear();
		JsonNode saved = json(postAs(u, "/api/contents/{id}/edit", Map.of(
				"cards", List.of(Map.of("index", 1, "slots", Map.of("title", "따뜻함이 오래가는 텀블러"))),
				"hashtags", List.of("텀블러", "#보온"), "acceptWarnings", false), c1));
		assertThat(saved.path("version").asInt()).isEqualTo(2);
		JsonNode v2 = json(getAs(u, "/api/requests/{id}", id)).path("content");
		assertThat(v2.path("cards").path(0).path("slots").path(0).path("text").asString()).isEqualTo("따뜻함이 오래가는 텀블러");
		assertThat(v2.path("hashtags").toString()).isEqualTo("[\"#텀블러\",\"#보온\"]");
		assertThat(rendered).hasSize(1);
		assertThat(rendered.getFirst().cardPhotos()).containsKeys(1, 3);

		// 규칙 위반은 저장하지 않는다: 글자 수 초과, 의학 표현
		JsonNode tooLong = json(postAs(u, "/api/contents/{id}/edit", Map.of("cards",
				List.of(Map.of("index", 1, "slots", Map.of("title", "가".repeat(titleMax + 1))))), v2.path("id").asString())
				.andExpect(status().isUnprocessableContent()));
		assertThat(tooLong.path("problems").size()).isPositive();
		JsonNode medical = json(postAs(u, "/api/contents/{id}/edit", Map.of("cards",
				List.of(Map.of("index", 1, "slots", Map.of("title", "염증까지 잡는 텀블러")))), v2.path("id").asString())
				.andExpect(status().isUnprocessableContent()));
		assertThat(medical.path("problems").path(0).path("rule").asString()).isEqualTo("질병 예방·치료 표현");
		// 바뀐 게 없으면 거절, 없는 칸은 거절
		postAs(u, "/api/contents/{id}/edit", Map.of("caption", v2.path("caption").asString()), v2.path("id").asString())
				.andExpect(status().isBadRequest());
		postAs(u, "/api/contents/{id}/edit", Map.of("cards", List.of(Map.of("index", 1, "slots", Map.of("nope", "x")))),
				v2.path("id").asString()).andExpect(status().isBadRequest());

		// AI로 카드 하나 다시 쓰기 → 버전 3
		JsonNode rewritten = json(postAs(u, "/api/contents/{id}/rewrite", Map.of("card", 2, "instruction", "더 짧게"),
				v2.path("id").asString()));
		assertThat(rewritten.path("version").asInt()).isEqualTo(3);
		postAs(u, "/api/contents/{id}/rewrite", Map.of("card", 99), v2.path("id").asString())
				.andExpect(status().isBadRequest());

		// 버전 기록: 최신이 먼저, 어떻게 생긴 버전인지와 바뀐 곳
		JsonNode versions = json(getAs(u, "/api/requests/{id}/versions", id));
		assertThat(versions.size()).isEqualTo(3);
		assertThat(versions.findValuesAsString("origin")).containsExactly("REWRITE", "EDIT", "GENERATE");
		assertThat(versions.path(0).path("note").asString()).isEqualTo("2번 카드 · 더 짧게");
		assertThat(versions.path(1).path("note").asString()).isEqualTo("직접 고침 · 1번 카드 제목, 해시태그");
		JsonNode old = json(getAs(u, "/api/requests/{id}/versions/{v}", id, 1));
		assertThat(old.path("latest").asBoolean()).isFalse();
		assertThat(old.path("cards").path(0).path("slots").path(0).path("text").asString())
				.isEqualTo(v1.path("cards").path(0).path("slots").path(0).path("text").asString());

		// 되돌리기: v1을 복사해 v4로 (다시 그리지 않고 같은 카드 이미지)
		rendered.clear();
		JsonNode restored = json(postAs(u, "/api/contents/{id}/restore", Map.of(), c1));
		assertThat(restored.path("version").asInt()).isEqualTo(4);
		assertThat(rendered).isEmpty();
		JsonNode v4 = json(getAs(u, "/api/requests/{id}", id)).path("content");
		assertThat(v4.path("origin").asString()).isEqualTo("RESTORE");
		assertThat(v4.path("note").asString()).isEqualTo("v1(으)로 되돌림");
		assertThat(v4.path("hashtags")).isEqualTo(v1.path("hashtags"));
		assertThat(v4.path("reviews").size()).isEqualTo(v1.path("reviews").size());
		postAs(u, "/api/contents/{id}/restore", Map.of(), v4.path("id").asString()).andExpect(status().isBadRequest());

		// 다른 사용자는 고치거나 되돌릴 수 없다
		postAs(newUser(), "/api/contents/{id}/edit", Map.of("caption", "x"), c1).andExpect(status().isNotFound());
		postAs(newUser(), "/api/contents/{id}/restore", Map.of(), c1).andExpect(status().isNotFound());
		getAs(newUser(), "/api/requests/{id}/versions", id).andExpect(status().isNotFound());
	}

	/** 예전 광고의 태그 8개: 내려받기는 5개만, 카드 문장만 고쳐도 5개로 저장한다. 직접 넣은 초과 태그는 거절한다. */
	@Test
	void legacyHashtagsAreLimitedOnDownloadAndCardEdit() throws Exception {
		when(renderer.render(any())).thenAnswer(inv -> ((RenderInput) inv.getArgument(0)).copy().cards().stream()
				.map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList());
		User u = newUser();
		String product = createProduct(u, "예전광고");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		UUID requestId = UUID.fromString(json(postAs(u, "/api/requests", Map.of("productId", product,
				"goal", "PURCHASE", "template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString());
		drain();

		// 새 생성 경로는 이미 태그를 줄이므로, 저장소에 예전 광고 버전을 넣어 재현한다.
		UserId userId = new UserId(u.id());
		var generated = contents.latest(userId, requestId).orElseThrow();
		List<String> tags = List.of("#텀블러", "#보온", "#출근", "#커피", "#일상", "#선물", "#사무실", "#겨울");
		var legacyCopy = new CopyResult(generated.copy().template(), generated.copy().cards(), generated.copy().caption(), tags);
		UUID legacyId = UUID.randomUUID();
		contents.insert(userId, legacyId, requestId, 2, generated.plan(), legacyCopy, generated.cardPaths(),
				generated.usage(), generated.durationMs(), generated.photoPlan(), generated.design(), List.of());

		byte[] zip = call(u, get("/api/contents/{id}/download", legacyId)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();
		String caption = null;
		try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			for (var entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
				if (entry.getName().equals("caption.txt")) caption = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			}
		}
		assertThat(caption).isEqualTo(legacyCopy.caption() + "\n\n" + String.join(" ", tags.subList(0, 5)));
		assertThat(contents.find(userId, legacyId).orElseThrow().copy().hashtags()).containsExactlyElementsOf(tags);

		JsonNode saved = json(postAs(u, "/api/contents/{id}/edit", Map.of("cards",
				List.of(Map.of("index", 1, "slots", Map.of("title", "따뜻함이 오래가는 텀블러")))), legacyId)
				.andExpect(status().isOk()));
		assertThat(saved.path("version").asInt()).isEqualTo(3);
		var edited = contents.find(userId, UUID.fromString(saved.path("contentId").asString())).orElseThrow();
		assertThat(edited.copy().hashtags()).containsExactlyElementsOf(tags.subList(0, 5));
		assertThat(edited.copy().cards().getFirst().slot("title").text()).isEqualTo("따뜻함이 오래가는 텀블러");
		assertThat(contents.find(userId, legacyId).orElseThrow().copy().hashtags()).containsExactlyElementsOf(tags);

		JsonNode rejected = json(postAs(u, "/api/contents/{id}/edit", Map.of("hashtags", tags.subList(0, 6)), edited.id())
				.andExpect(status().isUnprocessableContent()));
		assertThat(rejected.path("problems").findValuesAsString("rule")).contains("해시태그 수");
		assertThat(contents.latest(userId, requestId).orElseThrow().id()).isEqualTo(edited.id());
	}

	/** 카드 사진 바꾸기: 그 카드만 다른 제품 사진으로 바꿔 새 버전으로. 문장·검수는 그대로, 사진 없는 카드는 바꿀 수 없다 */
	@Test
	void cardPhotoCanBeChangedAsNewVersion() throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "사진바꾸기");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addContentFacts(u, product);
		String main = uploadPhoto(u, product, "PRODUCT").path("id").asString();
		String detail = uploadPhoto(u, product, "DETAIL").path("id").asString();
		// 로고는 고를 수 있는 사진이 아니다
		String brand = json(getAs(u, "/api/products/{id}", product)).path("product").path("brandId").asString();
		call(u, multipart("/api/brands/{id}/logo", brand)
				.file(new MockMultipartFile("file", "l.png", "image/png", Samples.photo(Color.WHITE, Color.GRAY))))
				.andExpect(status().isOk());
		String id = json(postAs(u, "/api/requests", Map.of("cardCount", 8, "productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString();
		drain();
		JsonNode v1 = json(getAs(u, "/api/requests/{id}", id)).path("content");
		String c1 = v1.path("id").asString();
		// 맨 앞 사진이 표지에, 문제 제기 카드(2)는 사진 없는 카드
		assertThat(v1.path("cards").path(0).path("photoId").asString()).isEqualTo(main);
		assertThat(v1.path("cards").path(1).path("photoId").isNull()).isTrue();

		// 고를 사진: 사진 순서대로(맨 앞이 대표), 로고는 빠진다. 어느 카드에 쓰였는지 함께
		JsonNode choices = json(getAs(u, "/api/contents/{id}/photo-choices", c1));
		assertThat(choices.findValuesAsString("id")).containsExactly(main, detail);
		assertThat(choices.path(0).path("cards").toString()).contains("1");
		assertThat(choices.path(0).path("url").asString()).contains("/api/public/files/");
		assertThat(choices.path(0).path("excludedReason").isNull()).isTrue();

		// 표지 사진을 디테일 사진으로 → 버전 2. 그 카드만 바뀌고 문장·검수는 그대로
		rendered.clear();
		JsonNode saved = json(postAs(u, "/api/contents/{id}/photo", Map.of("card", 1, "photoId", detail), c1));
		assertThat(saved.path("version").asInt()).isEqualTo(2);
		assertThat(rendered).hasSize(1);
		JsonNode v2 = json(getAs(u, "/api/requests/{id}", id)).path("content");
		assertThat(v2.path("origin").asString()).isEqualTo("PHOTO");
		assertThat(v2.path("note").asString()).isEqualTo("1번 카드 사진 바꿈");
		assertThat(v2.path("cards").path(0).path("photoId").asString()).isEqualTo(detail);
		for (int i = 1; i < v1.path("cards").size(); i++) {
			assertThat(v2.path("cards").path(i).path("photoId")).isEqualTo(v1.path("cards").path(i).path("photoId"));
			assertThat(v2.path("cards").path(i).path("slots")).isEqualTo(v1.path("cards").path(i).path("slots"));
		}
		assertThat(v2.path("caption")).isEqualTo(v1.path("caption"));
		assertThat(v2.path("reviews").size()).isEqualTo(v1.path("reviews").size());
		assertThat(json(getAs(u, "/api/contents/{id}/photo-choices", v2.path("id").asString())).path(1).path("cards").toString())
				.contains("1");

		// 이미 그 사진, 사진 없는 카드, 이 제품 사진이 아님, 없는 카드, 사진을 안 보냄은 거절
		String c2 = v2.path("id").asString();
		postAs(u, "/api/contents/{id}/photo", Map.of("card", 1, "photoId", detail), c2).andExpect(status().isBadRequest());
		postAs(u, "/api/contents/{id}/photo", Map.of("card", 2, "photoId", main), c2).andExpect(status().isBadRequest());
		postAs(u, "/api/contents/{id}/photo", Map.of("card", 1, "photoId", java.util.UUID.randomUUID().toString()), c2)
				.andExpect(status().isBadRequest());
		postAs(u, "/api/contents/{id}/photo", Map.of("card", 99, "photoId", main), c2).andExpect(status().isBadRequest());
		postAs(u, "/api/contents/{id}/photo", Map.of("card", 1), c2).andExpect(status().isBadRequest());
		JsonNode versions = json(getAs(u, "/api/requests/{id}/versions", id));
		assertThat(versions.findValuesAsString("origin")).containsExactly("PHOTO", "GENERATE");

		// 다른 사용자는 볼 수도 바꿀 수도 없다
		getAs(newUser(), "/api/contents/{id}/photo-choices", c2).andExpect(status().isNotFound());
		postAs(newUser(), "/api/contents/{id}/photo", Map.of("card", 1, "photoId", main), c2).andExpect(status().isNotFound());
	}

	@Test
	void targetBelongsToProductAndFallsBackToBrand() throws Exception {
		User u = newUser();
		String product = createProduct(u, "타깃");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		var choices = new java.util.HashMap<String, Object>(Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"));
		// 고르지 않으면 브랜드 타깃 (자동)
		JsonNode first = json(postAs(u, "/api/requests", choices));
		assertThat(first.path("brief").path("target").asString()).isEqualTo("20대 직장인");
		assertThat(first.path("brief").path("autoFilled").toString()).contains("TARGET");

		// 광고 제작에서 바꾸면 그 광고에 쓰고 제품에 기억한다
		choices.put("target", "가방 속 정리가 고민인 대학생");
		JsonNode second = json(postAs(u, "/api/requests", choices));
		assertThat(second.path("brief").path("target").asString()).isEqualTo("가방 속 정리가 고민인 대학생");
		assertThat(second.path("brief").path("autoFilled").toString()).doesNotContain("TARGET");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("product").path("target").asString())
				.isEqualTo("가방 속 정리가 고민인 대학생");

		// 대상 항목을 보내지 않은 기존 요청은 제품 타깃이 기본
		choices.remove("target");
		assertThat(json(postAs(u, "/api/requests", choices)).path("brief").path("target").asString())
				.isEqualTo("가방 속 정리가 고민인 대학생");
        // 만들기 화면에서 비워 보낸 경우는 누구나. 기억된 제품 대상은 유지한다.
        for (var target : List.of("", "  ")) {
            choices.put("target", target);
            JsonNode anyone = json(postAs(u, "/api/requests", choices));
            assertThat(anyone.path("brief").path("target").asString())
                    .isEqualTo("특정 대상 없음 — 이 제품을 살 만한 누구나");
            assertThat(anyone.path("brief").path("autoFilled").toString()).doesNotContain("TARGET");
            assertThat(json(getAs(u, "/api/products/{id}", product)).path("product").path("target").asString())
                    .isEqualTo("가방 속 정리가 고민인 대학생");
        }
        choices.remove("target");
		// 제품 정보를 고쳐도 타깃을 안 보내면 그대로, 빈 값이면 브랜드 타깃으로
		putAs(u, "/api/products/{id}", Map.of("name", "타깃 파우치"), product).andExpect(status().isOk());
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("product").path("target").asString())
				.isEqualTo("가방 속 정리가 고민인 대학생");
		putAs(u, "/api/products/{id}", Map.of("name", "타깃 파우치", "target", ""), product).andExpect(status().isOk());
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("product").path("target").isNull()).isTrue();
		drain();
	}

	/** 간편 모드 장점 찾기: 링크·사진이 없으면 안내만, 사진이 있으면 후보를 내고 저장은 하지 않는다. */
	@Test
	void factSuggestionsNeedAPhotoOrLinkAndAreNotSavedByThemselves() throws Exception {
		User u = newUser();
		String product = createProduct(u, "찾기");
		// createProduct는 example.com 판매 링크를 넣는다: 테스트에서는 바깥으로 나가지 않도록 링크를 비운다
		putAs(u, "/api/products/{id}", Map.of("name", "찾기 텀블러", "salesUrl", ""), product).andExpect(status().isOk());
		JsonNode none = json(postAs(u, "/api/products/{id}/fact-suggestions", Map.of(), product));
		assertThat(none.path("suggestions").size()).isZero();
		assertThat(none.path("note").asString()).contains("사진");

		uploadPhoto(u, product, null);
		JsonNode found = json(postAs(u, "/api/products/{id}/fact-suggestions", Map.of(), product));
		assertThat(found.path("suggestions").path(0).path("source").asString()).isEqualTo("PHOTO");
		assertThat(found.path("suggestions").path(0).path("evidence").asString()).isEqualTo("제품 사진에서 확인");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").size()).isZero();
	}

	/** 판매 링크 사진 가져오기: "내 상품 사진" 확인이 없으면 거절, 링크가 없거나 내부 주소면 안내만 한다. */
	@Test
	void photoImportNeedsOwnershipConfirmationAndSafeLink() throws Exception {
		User u = newUser();
		String product = createProduct(u, "가져오기");
		postAs(u, "/api/products/{id}/photo-candidates", Map.of("ownPhotos", false), product).andExpect(status().isBadRequest());
		postAs(u, "/api/products/{id}/photo-import", Map.of("ownPhotos", false, "urls", List.of("https://a.com/x.jpg")), product)
				.andExpect(status().isBadRequest());

		putAs(u, "/api/products/{id}", Map.of("name", "가져오기 텀블러", "salesUrl", ""), product).andExpect(status().isOk());
		JsonNode none = json(postAs(u, "/api/products/{id}/photo-candidates", Map.of("ownPhotos", true), product));
		assertThat(none.path("candidates").size()).isZero();
		assertThat(none.path("note").asString()).contains("판매 링크");

		// 내부 주소는 읽지 않는다
		putAs(u, "/api/products/{id}", Map.of("name", "가져오기 텀블러", "salesUrl", "http://127.0.0.1/admin"), product)
				.andExpect(status().isOk());
		JsonNode blocked = json(postAs(u, "/api/products/{id}/photo-candidates", Map.of("ownPhotos", true), product));
		assertThat(blocked.path("note").asString()).contains("읽을 수 없어요");
		JsonNode imp = json(postAs(u, "/api/products/{id}/photo-import",
				Map.of("ownPhotos", true, "urls", List.of("http://169.254.169.254/latest/meta-data")), product));
		assertThat(imp.path("assetIds").size()).isZero();
		assertThat(imp.path("failures").path(0).asString()).contains("읽을 수 없어요");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("photos").size()).isZero();

		// 다른 사람의 제품은 가져올 수 없다
		postAs(newUser(), "/api/products/{id}/photo-candidates", Map.of("ownPhotos", true), product).andExpect(status().isNotFound());
	}

	/** 말투·색은 광고 제작에서 고른다. 안 고르면 알아서 나오고, 고른 값은 다음 광고의 기본값으로 기억한다. */
	@Test
	void toneAndColorAreChosenPerAdAndRememberedAsDefaults() throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "꾸미기");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		var base = new java.util.HashMap<String, Object>(Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"));

		// 아무것도 안 고르면 그대로 만들어진다 (말투는 브랜드 기본값이 (자동)으로)
		JsonNode plain = json(postAs(u, "/api/requests", base));
		assertThat(plain.path("status").asString()).isEqualTo("QUEUED");

		// 이번 광고에서 말투와 색을 고르면 그 광고에 쓰이고, 브랜드에 기억된다
		base.put("tone", "발랄함");
		base.put("look", Map.of("color", "#2E7D32", "honorific", false, "emoji", true));
		JsonNode chosen = json(postAs(u, "/api/requests", base));
		assertThat(chosen.path("brief").path("tone").asString()).isEqualTo("발랄함");
		assertThat(chosen.path("brief").path("autoFilled").toString()).doesNotContain("TONE");
		JsonNode brand = json(getAs(u, "/api/brands")).path(0);
		assertThat(brand.path("tone").path("personality").asString()).isEqualTo("발랄함");
		assertThat(brand.path("tone").path("honorific").asBoolean()).isFalse();
		assertThat(brand.path("tone").path("emoji").asBoolean()).isTrue();
		assertThat(brand.path("design").path("primaryColor").asString()).isEqualTo("#2E7D32");

		drain();
		// 고른 색은 그 광고의 카드에만 쓰고(렌더러에 전달), 말투는 프롬프트에 들어간다
		assertThat(rendered).anySatisfy(r -> assertThat(r.brand().design().primaryColor()).isEqualTo("#2E7D32"));
	}

	/** 장르: 고르면 그 장르의 카드 틀로 만들고 제품에 기억한다. 준비 중인 장르는 거절한다. */
	@Test
	void genreSelectsTemplateIsRememberedAndUnavailableOnesAreRefused() throws Exception {
		User u = newUser();
		String product = createProduct(u, "장르");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		var base = new java.util.HashMap<String, Object>(Map.of("productId", product, "goal", "PURCHASE", "keyFactId", "fact_01"));

		// 장르 목록: 5개 사용 가능(화장품·식품 포함), 나머지는 준비 중 + 이유
		JsonNode genres = json(getAs(u, "/api/genres"));
		assertThat(genres.findValuesAsString("id")).contains("FASHION", "GOODS", "APP", "BEAUTY", "FOOD", "MUSIC", "PERSON");
		assertThat(genres.path(3).path("available").asBoolean()).isTrue();
		assertThat(genres.path(4).path("id").asString()).isEqualTo("FOOD");
		assertThat(genres.path(4).path("available").asBoolean()).isTrue();
		for (JsonNode genre : genres) {
			var options = genre.path("evidenceOptions");
			boolean app = genre.path("id").asString().equals("APP");
			assertThat(options.size()).isEqualTo(app ? 5 : 4);
			assertThat(options.path(0).asString()).isEqualTo(app
					? "서비스에서 직접 확인할 수 있는 기능" : "제품·포장에 표시된 정보");
			assertThat(options.path(options.size() - 1).asString()).isEqualTo("인증서·시험 성적서");
		}
		assertThat(genres.path(5).path("available").asBoolean()).isFalse();
		assertThat(genres.path(5).path("notReady").asString()).isNotBlank();

		base.put("genre", "FASHION");
		JsonNode fashion = json(postAs(u, "/api/requests", base));
		assertThat(fashion.path("brief").path("template").asString()).isEqualTo("MIXED");
		base.put("genre", "BEAUTY");
		assertThat(json(postAs(u, "/api/requests", base)).path("brief").path("template").asString()).isEqualTo("MIXED");
		base.put("genre", "APP");
		assertThat(json(postAs(u, "/api/requests", base)).path("brief").path("template").asString()).isEqualTo("APP_SHOWCASE");

		// 준비 중인 장르는 만들 수 없다
		base.put("genre", "MUSIC");
		postAs(u, "/api/requests", base).andExpect(status().isBadRequest());

		// 장르를 안 고르면 제품에 기억된 장르(마지막으로 쓴 APP)가 기본
		String brandId = json(getAs(u, "/api/products/{id}", product)).path("product").path("brandId").asString();
		assertThat(json(getAs(u, "/api/brands/{brandId}/products", brandId)).path(0).path("genre").asString()).isEqualTo("APP");
		String second = json(postAs(u, "/api/brands/{id}/products", Map.of("name", "다른 옷"), brandId))
				.path("product").path("id").asString();
		addFact(u, second, "면 소재", "제품 표시");
		JsonNode grouped = json(postAs(u, "/api/requests", Map.of("brandId", brandId, "genre", "FASHION",
				"subject", Map.of("mode", "PRODUCTS", "productIds", List.of(product, second)))));
		assertThat(grouped.path("brief").path("template").asString()).isEqualTo("FASHION_LOOK");
		base.remove("genre");
		base.remove("template");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("product").path("genre").asString()).isEqualTo("APP");
		drain();
	}

	/** 카드 장수: 3장부터 10장까지 정할 수 있고, 범위 밖이면 거절한다. 정한 장수대로 카피와 카드가 나온다. */
	@Test
	void cardCountIsChosenAndAppliedEndToEnd() throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "장수");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addContentFacts(u, product);
		addFact(u, product, "무게 280g", "실측");
		var base = new java.util.HashMap<String, Object>(Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"));

		base.put("cardCount", 2);
		postAs(u, "/api/requests", base).andExpect(status().isBadRequest());
		base.put("cardCount", 11);
		postAs(u, "/api/requests", base).andExpect(status().isBadRequest());
		base.put("template", "INFO");
		base.put("cardCount", 3);
		postAs(u, "/api/requests", base).andExpect(status().isBadRequest());

		List<String> ids = new ArrayList<>();
		base.put("template", "PRODUCT_INTRO");
		for (int n : new int[] { 3, 5, 10 }) {
			base.put("cardCount", n);
			ids.add(json(postAs(u, "/api/requests", base)).path("id").asString());
		}
		drain();
		int[] want = { 3, 5, 10 };
		for (int i = 0; i < ids.size(); i++) {
			JsonNode done = json(getAs(u, "/api/requests/{id}", ids.get(i)));
			assertThat(done.path("status").asString()).as(done.path("error").asString()).isEqualTo("DONE");
			assertThat(done.path("content").path("cards").size()).isEqualTo(want[i]);
			assertThat(done.path("content").path("cards").path(0).path("role").asString()).isEqualTo("COVER");
			assertThat(done.path("content").path("cards").path(want[i] - 1).path("role").asString()).isEqualTo("CTA");
		}
		// 장수를 고르지 않으면 사실 수에 맞춘다: 사실이 하나뿐이어도 기본 8장이 아니라 최소 장수 (같은 사실 반복 방지)
		String single = createProduct(u, "사실 하나");
		addFact(u, single, "용량 350ml", "실측");
		String auto = json(postAs(u, "/api/requests", Map.of("productId", single, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString();
		assertThat(json(getAs(u, "/api/requests/{id}", auto)).path("brief").path("cardCount").asInt()).isEqualTo(3);

		// 장르 목록에 장수 범위
		JsonNode g = json(getAs(u, "/api/genres")).path(0);
		assertThat(g.path("minCards").asInt()).isEqualTo(3);
		assertThat(g.path("maxCards").asInt()).isEqualTo(10);
		assertThat(g.path("defaultCards").asInt()).isEqualTo(8);
	}

	/** 광고 옵션: 고른 글 배치·가격이 렌더러까지 가고, 사진 전부 쓰기면 장수가 사진 수에 맞춰 늘고 사진이 모두 들어간다. 브랜드에 기억된다 */
	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.ValueSource(strings = {"PRODUCT_INTRO", "MIXED"})
	void adOptionsReachTheRendererAndAreRemembered(String template) throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "옵션");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addFact(u, product, "무게 280g", "실측");
		if (template.equals("PRODUCT_INTRO")) addContentFacts(u, product);
		for (int i = 0; i < 6; i++) uploadPhoto(u, product, "PRODUCT");
		var body = new java.util.HashMap<String, Object>(Map.of("productId", product, "goal", "PURCHASE", "genre", "FASHION",
				"keyFactId", "fact_01", "template", template,
				"look", Map.of("photoUse", "ALL", "textLayout", "SEPARATE", "showPrice", false, "cutout", false)));
		String id = json(postAs(u, "/api/requests", body)).path("id").asString();
		drain();
		JsonNode done = json(getAs(u, "/api/requests/{id}", id));
		assertThat(done.path("status").asString()).as(done.path("error").asString()).isEqualTo("DONE");
		RenderInput in = rendered.getLast();
		assertThat(in.options().textLayout()).isEqualTo(RenderInput.TextLayout.SEPARATE);
		assertThat(in.options().showPrice()).isFalse();
		// 소개형은 전부 쓰기, 혼합형은 역할에 맞는 사진만 쓴다.
		assertThat(in.cardPhotos()).hasSize(template.equals("MIXED") ? 2 : 6);
		if (template.equals("MIXED")) {
			assertThat(done.path("brief").path("mixedLayout").path("features").asInt()).isEqualTo(2);
			assertThat(done.path("brief").path("mixedLayout").path("omitted").findValuesAsString("role"))
					.containsExactly("SCENE", "SPEC", "QUOTE", "TERMS");
		}
		// 다음 광고는 고르지 않아도 브랜드에 기억된 옵션을 쓴다
		body.remove("look");
		String again = json(postAs(u, "/api/requests", body)).path("id").asString();
		drain();
		assertThat(rendered.getLast().options().textLayout()).isEqualTo(RenderInput.TextLayout.SEPARATE);
		assertThat(json(getAs(u, "/api/requests/{id}", again)).path("status").asString()).isEqualTo("DONE");
	}

	/** 혼합형 선택 장수는 자료 범위 안에서만 받는다. */
	@Test
	void mixedCountRejectsOutsideMaterialRangeAndKeepsSelection() throws Exception {
		User u = newUser();
		String product = createProduct(u, "혼합형 장수");
		addFact(u, product, "용량 350ml", "실측");
		addFact(u, product, "무게 280g", "실측");
		var body = new java.util.HashMap<String, Object>(Map.of("productId", product, "goal", "PURCHASE", "template", "MIXED", "keyFactId", "fact_01"));
		body.remove("cardCount");
		int auto = json(postAs(u, "/api/requests", body)).path("brief").path("cardCount").asInt();
		assertThat(auto).isBetween(4, 8);
		for (int count : new int[]{2, auto + 1}) {
			body.put("cardCount", count);
			postAs(u, "/api/requests", body).andExpect(status().isBadRequest());
		}
		body.put("cardCount", 3);
		assertThat(json(postAs(u, "/api/requests", body)).path("brief").path("cardCount").asInt()).isEqualTo(3);
	}

	/** 상세 정보는 제품에 저장되고, 혼합형 상세 카드는 만들 때의 사본을 입력 그대로 그린다. 없으면 상세 카드가 빠진다 */
	@Test
	void productSpecsAreSavedAndDrawnAsEnteredOnMixedSpecCard() throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "상세");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		var lines = List.of(Map.of("label", " 용량 ", "value", "350ml"), Map.of("label", "관리", "value", "식기세척기 사용 가능"));
		JsonNode saved = json(putAs(u, "/api/products/{id}/specs", Map.of("lines", lines), product).andExpect(status().isOk()));
		assertThat(saved.path("product").path("specs").path("lines").path(0).path("label").asString()).isEqualTo("용량");
		JsonNode got = json(getAs(u, "/api/products/{id}", product)).path("product").path("specs").path("lines");
		assertThat(got.findValuesAsString("value")).containsExactly("350ml", "식기세척기 사용 가능");
		// 줄 수·길이·빈 값은 값 객체가 막는다
		var seven = java.util.Collections.nCopies(7, Map.of("label", "항목", "value", "내용"));
		for (Object bad : List.of(seven, List.of(Map.of("label", "용량", "value", " ")), List.of(Map.of("label", "가".repeat(21), "value", "내용")),
				List.of(Map.of("label", "용량", "value", "가".repeat(41)))))
			putAs(u, "/api/products/{id}/specs", Map.of("lines", bad), product).andExpect(status().isBadRequest());
		// 다른 사용자는 고칠 수 없다
		putAs(newUser(), "/api/products/{id}/specs", Map.of("lines", lines), product).andExpect(status().isNotFound());

		var body = Map.of("productId", product, "goal", "PURCHASE", "genre", "GOODS", "template", "MIXED", "keyFactId", "fact_01");
		String id = json(postAs(u, "/api/requests", body)).path("id").asString();
		drain();
		JsonNode done = json(getAs(u, "/api/requests/{id}", id));
		assertThat(done.path("status").asString()).as(done.path("error").asString()).isEqualTo("DONE");
		assertThat(done.path("brief").path("mixedLayout").path("omitted").findValuesAsString("role")).doesNotContain("SPEC");
		assertThat(done.path("content").path("cards").findValuesAsString("role")).containsExactly("COVER", "BENEFIT", "SPEC", "CTA");
		assertThat(rendered.getLast().options().specs().lines()).extracting(l -> l.label() + "=" + l.value())
				.containsExactly("용량=350ml", "관리=식기세척기 사용 가능");

		// 제품을 고쳐도 지난 광고의 브리프 사본은 그대로, 비우면 다음 광고에서 상세 카드가 빠진다
		putAs(u, "/api/products/{id}/specs", Map.of("lines", List.of()), product).andExpect(status().isOk());
		assertThat(json(getAs(u, "/api/requests/{id}", id)).path("brief").path("mixedLayout").path("specs").path("lines").size()).isEqualTo(2);
		String next = json(postAs(u, "/api/requests", body)).path("id").asString();
		drain();
		JsonNode without = json(getAs(u, "/api/requests/{id}", next));
		assertThat(without.path("brief").path("mixedLayout").path("omitted").findValuesAsString("reason")).contains("상세 정보가 없어 상세 카드는 빠져요");
		assertThat(without.path("content").path("cards").findValuesAsString("role")).doesNotContain("SPEC");
	}

	@Test
	void infoTemplateNeedsKnowledgeConfirmation() throws Exception {
		when(renderer.render(any())).thenAnswer(inv -> ((RenderInput) inv.getArgument(0)).copy().cards().stream()
				.map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList());
		User u = newUser();
		String product = createProduct(u, "온기로");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		String id = json(postAs(u, "/api/requests", Map.of("cardCount", 7, "productId", product, "goal", "INTEREST", "template", "INFO",
				"keyFactId", "fact_01", "text", "커피 식는 이유"))).path("id").asString();
		drain();
		JsonNode content = json(getAs(u, "/api/requests/{id}", id)).path("content");
		assertThat(content.path("generalKnowledge").size()).isEqualTo(4);
		assertThat(content.path("knowledgeConfirmed").asBoolean()).isFalse();
		call(u, post("/api/contents/{id}/confirm-knowledge", content.path("id").asString()))
				.andExpect(status().isNoContent());
		assertThat(json(getAs(u, "/api/requests/{id}", id)).path("content").path("knowledgeConfirmed").asBoolean()).isTrue();
	}

	@Test
	void adOptionsAreRememberedPerBrand() throws Exception {
		User u = newUser();
		String product = createProduct(u, "옵션");
		addFact(u, product, "보온 12시간", "자체 시험");
		var first = new java.util.HashMap<String, Object>(Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01",
				"look", Map.of("photoUse", "ALL", "textLayout", "SEPARATE", "showPrice", false, "cutout", true)));
		JsonNode a = json(postAs(u, "/api/requests", first));
		assertThat(a.path("brief").path("look").path("textLayout").asString()).isEqualTo("SEPARATE");
		// 다음 광고에서 고르지 않으면 브랜드에 기억된 옵션을 쓴다. 고른 것만 바뀐다
		JsonNode b = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01", "look", Map.of("showPrice", true))));
		var look = b.path("brief").path("look");
		assertThat(look.path("photoUse").asString()).isEqualTo("ALL");
		assertThat(look.path("cutout").asBoolean()).isTrue();
		assertThat(look.path("showPrice").asBoolean()).isTrue();
	}

	@Test
	void deletedProductIsHiddenButItsAdsStay() throws Exception {
		User u = newUser();
		String product = createProduct(u, "숨김");
		addFact(u, product, "보온 12시간", "자체 시험");
		String brand = json(getAs(u, "/api/products/{id}", product)).path("product").path("brandId").asString();
		String id = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString();

		// 다른 사람은 지울 수 없다
		call(newUser(), delete("/api/products/{id}", product)).andExpect(status().isNotFound());
		call(u, delete("/api/products/{id}", product)).andExpect(status().isNoContent());
		assertThat(json(getAs(u, "/api/brands/{id}/products", brand)).size()).isZero();
		// 지난 광고는 남는다
		getAs(u, "/api/requests/{id}", id).andExpect(status().isOk());
		call(u, delete("/api/products/{id}", product)).andExpect(status().isNotFound());
	}

	@Test
	void missingEvidenceIsAskedAndSavedToFacts() throws Exception {
		User u = newUser();
		String product = createProduct(u, "온기로");
		addFact(u, product, "새지 않는 이중 잠금", null);
		JsonNode r = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
				"template", "PRODUCT_INTRO", "keyFactId", "fact_01")));
		String id = r.path("id").asString();
		assertThat(fields(r)).containsExactly("EVIDENCE");
		assertThat(r.path("status").asString()).isEqualTo("NEEDS_INPUT");

		// 근거는 버튼으로도 고를 수 있다
		assertThat(r.path("brief").path("questions").path(0).path("options").size()).isGreaterThan(0);
		r = json(postAs(u, "/api/requests/{id}/answers", Map.of("answers", Map.of("EVIDENCE", "자체 낙하·누수 시험")), id));
		assertThat(r.path("status").asString()).isEqualTo("QUEUED");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").path(0).path("evidence").asString())
				.isEqualTo("자체 낙하·누수 시험");
	}

	@Test
	void photosGoOnlyOnCardsThatTakePhotos() throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "사진많음");
		addFact(u, product, "보온 12시간", "자체 시험");
		addContentFacts(u, product);
		// 대표 사진만 5장: 제품 소개형에서 대표 사진을 쓰는 카드는 표지·제품 등장 2장뿐
		for (int i = 0; i < 5; i++) {
			uploadPhoto(u, product, "PRODUCT");
		}
		postAs(u, "/api/requests", Map.of("cardCount", 8, "productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO",
				"keyFactId", "fact_01"));
		drain();
		RenderInput mine = rendered.stream().filter(r -> product.equals(r.product().id().toString())).findFirst().orElseThrow();
		assertThat(mine.cardPhotos()).containsOnlyKeys(1, 3);
		// 같은 사진을 두 번 쓰지 않는다
		assertThat(mine.cardPhotos().get(1).bytes()).isNotSameAs(mine.cardPhotos().get(3).bytes());
	}

	@Test
	void onlyTextAsksForWhatIsMissing() throws Exception {
		User u = newUser();
		String product = createProduct(u, "온기로");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		// 아무것도 안 고르고 요청 한 줄만: 추론한 목적은 확인을 받고, 구성은 추천해서 묻는다
		JsonNode req = json(postAs(u, "/api/requests", Map.of("productId", product, "text", "보온 12시간 강조해서 구매 유도")));
		assertThat(req.path("status").asString()).isEqualTo("NEEDS_INPUT");
		assertThat(fields(req)).containsExactly("GOAL", "TEMPLATE");
		assertThat(req.path("brief").path("autoFilled").toString()).contains("KEY_MESSAGE", "EVIDENCE");
		JsonNode answered = json(postAs(u, "/api/requests/{id}/answers",
				Map.of("answers", Map.of("GOAL", "PURCHASE", "TEMPLATE", "PRODUCT_INTRO")), req.path("id").asString()));
		assertThat(answered.path("status").asString()).isEqualTo("QUEUED");
	}

	@Test
	void photoKindsAreChosenAutomaticallyAndCanBeChanged() throws Exception {
		User u = newUser();
		String product = createProduct(u, "온기로");
		// 종류를 안 고르면: 첫 장은 대표(제품 단독), 그다음은 사용 장면·디테일 중 적은 쪽
		assertThat(uploadPhoto(u, product, null).path("kind").asString()).isEqualTo("PRODUCT");
		assertThat(uploadPhoto(u, product, null).path("kind").asString()).isEqualTo("SCENE");
		JsonNode third = uploadPhoto(u, product, null);
		assertThat(third.path("kind").asString()).isEqualTo("DETAIL");
		assertThat(uploadPhoto(u, product, null).path("kind").asString()).isEqualTo("SCENE");

		JsonNode changed = json(call(u, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.patch("/api/products/{id}/photos/{p}", product, third.path("id").asString())
				.contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"kind\":\"PRODUCT\"}")));
		assertThat(changed.path("kind").asString()).isEqualTo("PRODUCT");
		call(u, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
				.delete("/api/products/{id}/photos/{p}", product, third.path("id").asString())).andExpect(status().isNoContent());
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("photos").size()).isEqualTo(3);

		// 로고는 제품 사진이 아니다
		call(u, multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "l.png", "image/png", Samples.photo(Color.WHITE, Color.GRAY)))
				.param("kind", "LOGO")).andExpect(status().isBadRequest());
	}

	@Test
	void productPhotosAreLimitedTo15() throws Exception {
		User u = newUser();
		String product = createProduct(u, "사진 많은 제품");
		for (int i = 0; i < 15; i++) uploadPhoto(u, product, null);
		JsonNode d = json(getAs(u, "/api/products/{id}", product));
		assertThat(d.path("photos").size()).isEqualTo(15);
		assertThat(d.path("photoLimit").asInt()).isEqualTo(15);
		// 16장째는 막고, 안 쓰는 사진을 빼라고 안내한다
		String detail = json(call(u, multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Samples.photo(Color.WHITE, Color.GRAY))))
				.andExpect(status().isBadRequest())).path("detail").asString();
		assertThat(detail).contains("15장까지");
		// 판매 링크에서 가져오기도 합쳐서 15장을 넘지 않는다 (사진을 받으러 가기 전에 막는다)
		postAs(u, "/api/products/{id}/photo-import", Map.of("ownPhotos", true, "urls", List.of("https://example.com/a.jpg")), product)
				.andExpect(status().isBadRequest());
	}

	@Test
	void secondAdOfSameProductReusesPhotosAndFacts() throws Exception {
		List<RenderInput> rendered = new ArrayList<>();
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput in = inv.getArgument(0);
			rendered.add(in);
			return in.copy().cards().stream().map(c -> new byte[] { (byte) 0xFF, (byte) 0xD8 }).toList();
		});
		User u = newUser();
		String product = createProduct(u, "온기로");
		uploadPhoto(u, product, null);
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		var choices = Map.of("productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO", "keyFactId", "fact_01");
		postAs(u, "/api/requests", choices);
		postAs(u, "/api/requests", choices); // 다시 올리지 않고 두 번째 광고
		drain();
		var mine = rendered.stream().filter(r -> product.equals(r.product().id().toString())).toList();
		assertThat(mine).hasSize(2).allSatisfy(r -> assertThat(r.cardPhotos()).containsKey(1));
		// 제품 목록: 사진·장점 수와 대표 사진
		String brand = json(getAs(u, "/api/brands")).path(0).path("id").asString();
		JsonNode list = json(getAs(u, "/api/brands/{id}/products", brand));
		assertThat(list.path(0).path("photoCount").asInt()).isEqualTo(1);
		assertThat(list.path(0).path("factCount").asInt()).isEqualTo(1);
		assertThat(list.path(0).path("thumbnailUrl").asString()).contains("/api/public/files/");
	}

	@Test
	void logoBelongsToBrandSettings() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "온기로");
		JsonNode d = json(call(u, multipart("/api/brands/{id}/logo", brand)
				.file(new MockMultipartFile("file", "l.png", "image/png", Samples.photo(Color.WHITE, Color.GRAY)))));
		assertThat(d.path("logoUrl").asString()).contains("/api/public/files/");
		// 브랜드 정보를 고쳐도 로고는 그대로
		putAs(u, "/api/brands/{id}", Map.of("name", "온기로 리뉴얼"), brand).andExpect(status().isOk());
		assertThat(json(getAs(u, "/api/brands/{id}", brand)).path("logoUrl").asString()).contains("/api/public/files/");
		// 목록에도 브랜드 칸 그대로 + 로고 주소
		JsonNode item = json(getAs(u, "/api/brands")).path(0);
		assertThat(item.path("name").asString()).isEqualTo("온기로 리뉴얼");
		assertThat(item.path("logoUrl").asString()).contains("/api/public/files/");
		call(u, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/brands/{id}/logo", brand))
				.andExpect(status().isNoContent());
		assertThat(json(getAs(u, "/api/brands/{id}", brand)).path("logoUrl").isNull()).isTrue();
		assertThat(json(getAs(u, "/api/brands")).path(0).path("logoUrl").isNull()).isTrue();
	}

	@Test
	void creativeChoiceRequiresPhotosAndSceneEvidence() throws Exception {
		User u = newUser();
		String product = createProduct(u, "예시 선택 검증");
		addFact(u, product, "무게280g", "가상 시험 실측");
		var choice = Map.of("version", "choice-v1", "direction", "LIFESTYLE", "preferences", List.of("BIG_PHOTO"), "layout", "PHOTO_FIRST");
		var body = Map.of("productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO", "keyFactId", "fact_01", "look", Map.of("creativeChoice", choice));
		postAs(u, "/api/requests", body).andExpect(status().isBadRequest());
		uploadPhoto(u, product, "PRODUCT");
		postAs(u, "/api/requests", body).andExpect(status().isBadRequest());
		uploadPhoto(u, product, "SCENE");
		postAs(u, "/api/requests", body).andExpect(status().isCreated());
	}

	/** 장수·사진·편집 시험은 충분한 사실을 두고 각각의 기능을 확인한다. */
	private void addContentFacts(User user, String product) throws Exception {
		for (String fact : List.of("무게 280g", "식기세척기 사용 가능", "넉넉한 손잡이", "뚜껑 분리 가능", "이중 잠금", "미끄럼 방지 받침", "넓은 입구", "실리콘 패킹"))
			addFact(user, product, fact, "제품 설명서");
	}

	private JsonNode uploadPhoto(User u, String product, String kind) throws Exception {
		var req = multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Samples.photo(Color.WHITE, Color.GRAY)));
		if (kind != null) req.param("kind", kind);
		return json(call(u, req).andExpect(status().isCreated()));
	}

	/** 대기열은 모든 테스트가 같이 쓰므로, 남은 작업까지 전부 처리한다 */
	private void drain() {
		while (worker.runOnce()) {
		}
	}

	private static List<String> fields(JsonNode req) {
		List<String> out = new ArrayList<>();
		req.path("brief").path("questions").forEach(q -> out.add(q.path("field").asString()));
		return out;
	}
	@Test
	void reviewEvidenceIsCheckedAndStoredInBrief() throws Exception {
		User u = newUser();
		String product = createProduct(u, "후기 자료");
		uploadPhoto(u, product, null);
		addFact(u, product, "무게280g", "실측");
		var review = new java.util.HashMap<String,Object>(Map.of("productId", product, "quote", "가방에 넣기 편했어요", "sourceUrl", "https://example.com/review", "approved", false));
		var choice = new java.util.HashMap<String,Object>(Map.of("version", "choice-v1", "direction", "REVIEW", "preferences", List.of("FLOW"), "layout", "COPY_FIRST", "evidence", Map.of("review", review)));
		var input = Map.of("productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO", "keyFactId", "fact_01", "look", Map.of("creativeChoice", choice));
		postAs(u, "/api/requests", input).andExpect(status().isBadRequest());
		review.put("approved", true);
		review.put("productId", UUID.randomUUID().toString());
		postAs(u, "/api/requests", input).andExpect(status().isBadRequest());
		review.put("productId", product);
		JsonNode request = json(postAs(u, "/api/requests", input).andExpect(status().isCreated()));
		String id = request.path("id").asString();
		JsonNode stored = json(getAs(u, "/api/requests/{id}", id)).path("brief").path("look").path("creativeChoice").path("evidence").path("review");
		assertThat(stored.path("quote").asString()).isEqualTo("가방에 넣기 편했어요");
		assertThat(stored.path("sourceUrl").asString()).isEqualTo("https://example.com/review");
		assertThat(stored.path("approved").asBoolean()).isTrue();
		// 새 버전은 저장 전 쉬운 오류로 거절하고, 예전 버전·자료 형식의 300자는 유지한다.
		choice.put("version", "choice-v2");
		review.put("quote", "가".repeat(121));
		assertThat(json(postAs(u, "/api/requests", input).andExpect(status().isBadRequest())).path("detail").asString()).contains("120자");
		review.put("quote", "가".repeat(120));
		postAs(u, "/api/requests", input).andExpect(status().isCreated());
		choice.put("version", "choice-v1");
		review.put("quote", "가".repeat(300));
		postAs(u, "/api/requests", input).andExpect(status().isCreated());

	}

	@Test
	void offerRejectsFractionalPricesAndExpiredDatesAndStoresTerms() throws Exception {
		User u = newUser();
		String product = createProduct(u, "혜택 자료");
		uploadPhoto(u, product, null);
		addFact(u, product, "무게280g", "실측");
		var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
		var offer = new java.util.HashMap<String,Object>(Map.of("productId", product, "regularPrice", 30000, "salePrice", 20000.5,
				"startsOn", today.toString(), "endsOn", today.plusDays(1).toString(), "conditions", "회원 한정", "sourceUrl", "https://example.com/event", "salesUrl", "https://example.com/buy", "confirmed", true));
		var choice = Map.of("version", "choice-v1", "direction", "OFFER", "preferences", List.of("FLOW"), "layout", "COPY_FIRST", "evidence", Map.of("offer", offer));
		var input = Map.of("productId", product, "goal", "PURCHASE", "template", "PRODUCT_INTRO", "keyFactId", "fact_01", "look", Map.of("creativeChoice", choice));
		postAs(u, "/api/requests", input).andExpect(status().isBadRequest());
		offer.put("salePrice", 20000);
		offer.put("startsOn", today.minusDays(2).toString()); offer.put("endsOn", today.minusDays(1).toString());
		postAs(u, "/api/requests", input).andExpect(status().isBadRequest());
		offer.put("endsOn", today.plusDays(1).toString());
		JsonNode req = json(postAs(u, "/api/requests", input).andExpect(status().isCreated()));
		JsonNode stored = json(getAs(u, "/api/requests/{id}", req.path("id").asString())).path("brief").path("look").path("creativeChoice").path("evidence").path("offer");
		assertThat(stored.path("salePrice").asInt()).isEqualTo(20000);
		assertThat(stored.path("conditions").asString()).isEqualTo("회원 한정");
	}

}
