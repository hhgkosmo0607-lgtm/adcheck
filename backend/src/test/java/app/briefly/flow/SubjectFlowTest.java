package app.briefly.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;

import app.briefly.ad.application.port.CatalogReader;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.ad.adapter.out.persistence.ContentRepository;
import app.briefly.platform.ai.LlmClient;
import app.briefly.platform.job.JobWorker;
import app.briefly.ad.application.port.CardPainter;
import app.briefly.ad.adapter.out.persistence.RequestRepository;
import app.briefly.shared.domain.UserId;
import app.briefly.support.ApiTest;
import app.briefly.support.DemoLlmClient;
import app.briefly.support.IntegrationTest;
import app.briefly.support.Samples;

/** 단일 호환·여러 제품의 구분·제품 없는 주제·저장된 자료와 버전을 실제 API 흐름으로 확인한다. */
@IntegrationTest
@Import(SubjectFlowTest.FakeAi.class)
class SubjectFlowTest extends ApiTest {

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
	@Autowired
	CatalogReader catalog;
	@Autowired
	RequestRepository requests;

	@Autowired
	DataSource dataSource;

	void render() {
		when(renderer.render(any())).thenAnswer(inv -> {
			RenderInput input = inv.getArgument(0);
			return input.copy().cards().stream().map(c -> Samples.photo(Color.ORANGE, Color.BLACK)).toList();
		});
	}

	String product(User u, String brand, String name) throws Exception {
		String id = json(postAs(u, "/api/brands/{id}/products", Map.of("name", name), brand)).path("product").path("id").asString();
		addFact(u, id, name + "의 조절 기능", "제품 설명서");
		return id;
	}

	String photo(User u, String product) throws Exception {
		return json(call(u, multipart("/api/products/{id}/photos", product).file(new MockMultipartFile("file", "photo.jpg", "image/jpeg",
				Samples.photo(Color.BLUE, Color.WHITE))))).path("id").asString();
	}

	Map<String, Object> body(String brand, Map<String, Object> subject, int count) {
		return Map.of("brandId", brand, "subject", subject, "genre", "GOODS", "template", "PRODUCT_INTRO", "goal", "INTEREST",
				"cardCount", count, "target", "작은 방을 꾸미는 사람");
	}

	JsonNode done(User u, String id) throws Exception {
		while (worker.runOnce()) { }
		JsonNode result = json(getAs(u, "/api/requests/{id}", id));
		assertThat(result.path("status").asString()).as(result.path("error").asString()).isEqualTo("DONE");
		return result;
	}

	@ParameterizedTest
	@ValueSource(strings = {"PRODUCT", "PRODUCTS", "TOPIC"})
	void createdAdMovesBrandToFront(String mode) throws Exception {
		User u = newUser();
		String first = createBrand(u, "먼저 만든 브랜드");
		String second = createBrand(u, "나중에 만든 브랜드");
		String unused = createBrand(u, "사용하지 않은 브랜드");
		String a = product(u, first, "조명");
		String b = product(u, second, "무드등");
		assertThat(brandIds(u)).containsExactly(first, second, unused);
		postAs(u, "/api/requests", body(second, Map.of("mode", "PRODUCTS", "productIds", List.of(b)), 3))
				.andExpect(status().isCreated());
		assertThat(brandIds(u)).containsExactly(second, first, unused);
		Map<String, Object> input = switch (mode) {
			case "PRODUCT" -> Map.of("productId", a, "genre", "GOODS", "template", "PRODUCT_INTRO",
					"goal", "INTEREST", "keyFactId", "fact_01", "cardCount", 3);
			case "PRODUCTS" -> body(first, Map.of("mode", "PRODUCTS", "productIds", List.of(a)), 3);
			default -> body(first, Map.of("mode", "TOPIC", "topic", "조명 고르는 법", "content", "밝기와 각도를 확인하세요"), 4);
		};
		postAs(u, "/api/requests", input).andExpect(status().isCreated());
		assertThat(brandIds(u)).containsExactly(first, second, unused);
		// 다른 사용자는 브랜드를 사용한 것으로 바꿀 수 없다.
		postAs(newUser(), "/api/requests", input).andExpect(status().isNotFound());
		assertThat(brandIds(u)).containsExactly(first, second, unused);
	}

	private List<String> brandIds(User u) throws Exception {
		var ids = new ArrayList<String>();
		for (var brand : json(getAs(u, "/api/brands"))) ids.add(brand.path("id").asString());
		return ids;
	}

	@Test
	void migrationBackfillsLatestRequestAndKeepsUnusedBrandNull() throws Exception {
		String sql = new ClassPathResource("db/migration/V26__brand_last_used.sql")
				.getContentAsString(StandardCharsets.UTF_8);
		// 임시 표로 마이그레이션 전 상태를 만들고 실제 업무 표는 건드리지 않는다.
		try (var connection = dataSource.getConnection()) {
			connection.setAutoCommit(false);
			try (var statement = connection.createStatement()) {
				statement.execute("create temporary table brands (id int, user_id int) on commit drop");
				statement.execute("create temporary table requests (brand_id int, user_id int, created_at timestamptz) on commit drop");
				statement.execute("insert into brands values (1, 10), (2, 10), (3, 20)");
				statement.execute("""
						insert into requests values
						(1, 10, '2026-01-01T00:00:00Z'), (1, 10, '2026-02-01T00:00:00Z'),
						(1, 20, '2026-03-01T00:00:00Z'), (3, 20, '2026-01-15T00:00:00Z')
						""");
				statement.execute(sql);
				try (var rows = statement.executeQuery("select id, last_used_at from brands order by id")) {
					assertThat(rows.next()).isTrue();
					assertThat(rows.getTimestamp("last_used_at").toInstant().toString()).isEqualTo("2026-02-01T00:00:00Z");
					assertThat(rows.next()).isTrue();
					assertThat(rows.getTimestamp("last_used_at")).isNull();
					assertThat(rows.next()).isTrue();
					assertThat(rows.getTimestamp("last_used_at").toInstant().toString()).isEqualTo("2026-01-15T00:00:00Z");
					assertThat(rows.next()).isFalse();
				}
			} finally {
				connection.rollback();
			}
		}
	}

	@Test
	void singleSubjectKeepsProductContract() throws Exception {
		render();
		User u = newUser();
		String brand = createBrand(u, "단일");
		String p = product(u, brand, "조명");
		JsonNode req = json(postAs(u, "/api/requests", body(brand, Map.of("mode", "PRODUCTS", "productIds", List.of(p)), 3))
				.andExpect(status().isCreated()));
		assertThat(req.path("productId").asString()).isEqualTo(p);
		assertThat(done(u, req.path("id").asString()).path("content").path("cards").size()).isEqualTo(3);
	}

	@Test
	void singleSubjectAndProductIdResolveSameAutomaticBrief() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "같은 브리프");
		String p = product(u, brand, "조명");
		addFact(u, p, "밝기 조절", "제품 설명서");
		var input = new HashMap<String, Object>(Map.of("genre", "GOODS", "template", "PRODUCT_INTRO",
				"goal", "INTEREST", "text", "작은 방에 맞게 소개해줘", "keyFactId", "fact_02"));
		input.put("brandId", brand);
		input.put("subject", Map.of("mode", "PRODUCTS", "productIds", List.of(p)));
		String subjectId = json(postAs(u, "/api/requests", input).andExpect(status().isCreated())).path("id").asString();
		input.remove("brandId");
		input.remove("subject");
		input.put("productId", p);
		String productId = json(postAs(u, "/api/requests", input).andExpect(status().isCreated())).path("id").asString();
		var user = new UserId(u.id());
		var bySubject = requests.find(user, UUID.fromString(subjectId)).orElseThrow().brief();
		var byProduct = requests.find(user, UUID.fromString(productId)).orElseThrow().brief();
		assertThat(bySubject).isEqualTo(byProduct);
		assertThat(bySubject.cardCount()).isEqualTo(5);
		// 통합 화면에서 강조할 특징을 안 고르면 되묻지 않고 근거 있는 첫 특징을 쓴다
		input.remove("productId");
		input.remove("keyFactId");
		input.put("brandId", brand);
		input.put("subject", Map.of("mode", "PRODUCTS", "productIds", List.of(p)));
		String auto = json(postAs(u, "/api/requests", input).andExpect(status().isCreated())).path("id").asString();
		assertThat(requests.find(user, UUID.fromString(auto)).orElseThrow().brief().keyFactId()).isEqualTo("fact_01");
	}

	@Test
	void collectionKeepsOrderFactsPhotosAndVersions() throws Exception {
		render();
		User u = newUser();
		String brand = createBrand(u, "여러 제품");
		String a = product(u, brand, "책상 조명");
		String b = product(u, brand, "무드등");
		String pa = photo(u, a);
		String pb = photo(u, b);
		String id = json(postAs(u, "/api/requests", body(brand, Map.of("mode", "PRODUCTS", "productIds", List.of(b, a)), 4))
				.andExpect(status().isCreated())).path("id").asString();
		JsonNode result = done(u, id);
		String contentId = result.path("content").path("id").asString();
		var saved = contents.find(new UserId(u.id()), UUID.fromString(contentId)).orElseThrow();
		assertThat(saved.copy().subject().productIds()).containsExactly(UUID.fromString(b), UUID.fromString(a));
		assertThat(saved.copy().cards().get(1).slot("body").factIds()).containsExactly("p1_fact_01");
		assertThat(saved.copy().cards().get(2).slot("body").factIds()).containsExactly("p2_fact_01");
		assertThat(saved.photoPlan().cards()).containsEntry(2, UUID.fromString(pb)).containsEntry(3, UUID.fromString(pa));
		var brief = requests.find(new UserId(u.id()), UUID.fromString(id)).orElseThrow().brief().toBrief();
		var ctx = catalog.context(new UserId(u.id()), brief.brandId(), brief.productId(), brief.subject());
		var wrongCards = new ArrayList<>(saved.copy().cards());
		var old = wrongCards.get(1);
		wrongCards.set(1, new CardCopy(old.index(), old.role(), old.photoKind(), old.slots().stream()
				.map(slot -> new SlotCopy(slot.name(), slot.text(), List.of("p2_fact_01"), false)).toList()));
		var wrongCopy = new CopyResult(saved.copy().template(), wrongCards, saved.copy().caption(), saved.copy().hashtags(),
				saved.copy().coverOptions(), saved.copy().subject());
		assertThat(CopyValidator.validate(wrongCopy, brief, ctx)).anyMatch(problem -> problem.ruleLabel().equals("제품 구분"));
		JsonNode choices = json(getAs(u, "/api/contents/{id}/photo-choices", contentId));
		assertThat(choices.size()).isEqualTo(2);
		for (JsonNode choice : choices) {
			if (choice.path("id").asString().equals(pa)) {
				assertThat(choice.path("allowedCards").toString()).contains("3").doesNotContain("2");
			} else if (choice.path("id").asString().equals(pb)) {
				assertThat(choice.path("allowedCards").toString()).contains("2").doesNotContain("3");
			}
		}
		// 직접 고칠 때도 다른 제품의 사진은 거절한다.
		postAs(u, "/api/contents/{id}/photo", Map.of("card", 2, "photoId", pa), contentId).andExpect(status().isBadRequest());
		postAs(u, "/api/contents/{id}/edit", Map.of("caption", "두 조명을 소개해요", "acceptWarnings", false), contentId).andExpect(status().isOk());
		postAs(u, "/api/requests/{id}/regenerate", Map.of(), id).andExpect(status().isOk());
		JsonNode next = done(u, id);
		assertThat(next.path("content").path("version").asInt()).isEqualTo(3);
		assertThat(next.path("brief").path("subject").path("productIds").toString()).contains(b, a);
		postAs(u, "/api/contents/{id}/rewrite", Map.of("card", 2, "instruction", "짧게 소개"), next.path("content").path("id").asString())
				.andExpect(status().isOk());
		postAs(u, "/api/contents/{id}/restore", Map.of(), contentId).andExpect(status().isOk());
		JsonNode restored = json(getAs(u, "/api/requests/{id}", id));
		assertThat(restored.path("content").path("version").asInt()).isEqualTo(5);
	}

	@Test
	void topicWithoutProductUsesKnowledgeAndKeepsMaterials() throws Exception {
		render();
		User u = newUser();
		String brand = createBrand(u, "정보");
		String photo = json(call(u, multipart("/api/brands/{id}/topic-photos", brand).file(new MockMultipartFile("file", "reference.jpg",
				"image/jpeg", Samples.photo(Color.BLUE, Color.WHITE)))).andExpect(status().isCreated())).path("id").asString();
		String id = json(postAs(u, "/api/requests", body(brand, Map.of("mode", "TOPIC", "topic", "작은 방 조명 고르는 법", "content",
				"책상 조명은 각도 조절을 확인해요", "photoIds", List.of(photo)), 4)).andExpect(status().isCreated())).path("id").asString();
		JsonNode result = done(u, id);
		assertThat(result.path("productId").isNull()).isTrue();
		assertThat(result.path("productName").asString()).isEqualTo("작은 방 조명 고르는 법");
		String cid = result.path("content").path("id").asString();
		var saved = contents.find(new UserId(u.id()), UUID.fromString(cid)).orElseThrow();
		assertThat(saved.copy().cards().get(1).role().name()).isEqualTo("KNOWLEDGE");
		assertThat(saved.photoPlan().cards()).containsEntry(1, UUID.fromString(photo));
		assertThat(saved.knowledgeConfirmed()).isFalse();
		postAs(u, "/api/contents/{id}/edit", Map.of("caption", "조명 고르는 법을 저장해요", "acceptWarnings", false), cid).andExpect(status().isOk());
		postAs(u, "/api/requests/{id}/regenerate", Map.of(), id).andExpect(status().isOk());
		JsonNode next = done(u, id);
		assertThat(next.path("content").path("version").asInt()).isEqualTo(3);
		assertThat(next.path("brief").path("subject").path("content").asString()).isEqualTo("책상 조명은 각도 조절을 확인해요");
	}

	@Test
	void topicCanConnectProducts() throws Exception {
		render();
		User u = newUser();
		String brand = createBrand(u, "연결");
		String p = product(u, brand, "조명");
		String id = json(postAs(u, "/api/requests", body(brand, Map.of("mode", "TOPIC", "topic", "조명 고르는 법", "content", "각도 조절을 확인하세요",
				"productIds", List.of(p)), 4)).andExpect(status().isCreated())).path("id").asString();
		assertThat(done(u, id).path("content").path("cards").size()).isEqualTo(4);
	}

	@Test
	void duplicatesTooFewCardsAndUnprovenProductsAreRejected() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "검사");
		String p = product(u, brand, "조명");
		String b = product(u, brand, "무드등");
		postAs(u, "/api/requests", body(brand, Map.of("productIds", List.of(p, p)), 4)).andExpect(status().isBadRequest());
		postAs(u, "/api/requests", body(brand, Map.of("productIds", List.of(p, b)), 3)).andExpect(status().isBadRequest());
		String empty = json(postAs(u, "/api/brands/{id}/products", Map.of("name", "자료 없는 제품"), brand)).path("product").path("id").asString();
		postAs(u, "/api/requests", body(brand, Map.of("productIds", List.of(p, empty)), 4)).andExpect(status().isBadRequest());
	}

	@Test
	void foreignBrandAndOtherUserMaterialsAreRejected() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "내 브랜드");
		String other = product(u, createBrand(u, "다른 브랜드"), "다른 제품");
		postAs(u, "/api/requests", body(brand, Map.of("productIds", List.of(other)), 4)).andExpect(status().isBadRequest());
		User stranger = newUser();
		String foreign = product(stranger, createBrand(stranger, "타인"), "타인 제품");
		postAs(u, "/api/requests", body(brand, Map.of("productIds", List.of(foreign)), 4)).andExpect(status().isNotFound());
		postAs(u, "/api/requests", body(brand,
				Map.of("mode", "TOPIC", "topic", "정보", "content", "참고", "photoIds", List.of(UUID.randomUUID())), 4))
				.andExpect(status().isNotFound());
	}

	@Test
	void topicConnectsAtMostSevenProducts() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "관련 제품");
		List<String> ids = new java.util.ArrayList<>();
		for (int i = 1; i <= 8; i++) ids.add(product(u, brand, "제품" + i));
		// 표지·지식·정리 3장 + 관련 제품 8개 = 11장이라 10장 안에 들 수 없다
		postAs(u, "/api/requests", body(brand, Map.of("mode", "TOPIC", "topic", "고르는 법", "content", "확인할 것", "productIds", ids), 10))
				.andExpect(status().isBadRequest());
	}

	@Test
	void topicRequiresTitleAndContent() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "빈 주제");
		postAs(u, "/api/requests", body(brand, Map.of("mode", "TOPIC", "topic", "", "content", "자료"), 4)).andExpect(status().isBadRequest());
		postAs(u, "/api/requests", body(brand, Map.of("mode", "TOPIC", "topic", "주제", "content", ""), 4)).andExpect(status().isBadRequest());
	}
}
