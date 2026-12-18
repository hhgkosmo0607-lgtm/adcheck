package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import app.adcheck.catalog.application.ReadDocument;
import app.adcheck.page.application.port.PagePainter;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.JobLeaseLost;
import app.adcheck.shared.domain.UserId;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;
import app.adcheck.support.Samples;

/**
 * 내 저장소 흐름 (docs/store-flow.md, 가짜 AI·가짜 렌더러): 문서 올리기 → 확정 대기 사실 → 확정(값이 다르면 409) →
 * 새 값으로 바꾸기 → 이전 값이 든 글 검수 실패 → 되돌리기, 문서 삭제, 고른 사실·필수 고지로 글 만들기, 받은 글 검수, 다른 사용자 404.
 */
@IntegrationTest
@Import(StoreFlowTest.FakeAi.class)
class StoreFlowTest extends ApiTest {

	@TestConfiguration
	static class FakeAi {
		@Bean
		@Primary
		LlmClient demoLlm() {
			return new DemoLlmClient();
		}
	}

	private static final String BROCHURE = "온기로 텀블러 소개서\n보온이 24시간 유지됩니다.\n색상은 3가지입니다.\n담당자에게 문의하세요.\n";

	@MockitoBean
	PagePainter painter;

	@Autowired
	JobWorker worker;
	@Autowired
	JdbcClient jdbc;
	@Autowired
	ReadDocument readDocument;

	final List<PagePainter.Sheet> painted = new ArrayList<>();

	@BeforeEach
	void fakePainter() {
		doAnswer(inv -> {
			painted.add(inv.getArgument(0));
			return List.of(Samples.photo(Color.ORANGE, Color.WHITE));
		}).when(painter).paint(any());
	}

	@Test
	void documentFactsAreConfirmedAdoptedAndRestored() throws Exception {
		User u = newUser();
		String product = createProduct(u, "온기로");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addFact(u, product, "무게 280g", "실측");
		String oldId = fact(u, product, "fact_01").path("id").asString();
		// 예전부터 있던 사실은 확정·직접 입력이다
		assertThat(fact(u, product, "fact_01").path("status").asString()).isEqualTo("CONFIRMED");
		assertThat(fact(u, product, "fact_01").path("source").path("kind").asString()).isEqualTo("MANUAL");
		assertThat(fact(u, product, "fact_01").path("replacedBy").isNull()).isTrue();

		// 1) 문서를 올리면 바로 번호를 주고, 사실 뽑기는 작업이 한다
		String doc = upload(u, product, "소개서.txt", BROCHURE).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String docId = mapper.readTree(doc).path("id").asString();
		JsonNode queued = json(getAs(u, "/api/products/{id}/documents", product).andExpect(status().isOk())).path(0);
		assertThat(queued.path("id").asString()).isEqualTo(docId);
		assertThat(queued.path("name").asString()).isEqualTo("소개서.txt");
		assertThat(queued.path("status").asString()).isEqualTo("QUEUED");
		assertThat(queued.path("factCount").asInt()).isZero();
		drain();

		// 2) 문서에 실제로 있는 문장만 확정 대기로 들어온다 (가짜 AI가 섞은 문서에 없는 인용은 버려진다)
		JsonNode done = json(getAs(u, "/api/products/{id}/documents", product)).path(0);
		assertThat(done.path("status").asString()).as(done.path("error").asString()).isEqualTo("DONE");
		assertThat(done.path("stage").isNull()).isTrue();
		assertThat(done.path("factCount").asInt()).isEqualTo(2);
		assertThat(done.path("unreadPages").asInt()).isZero();
		assertThat(done.path("createdAt").asString()).isNotBlank();
		JsonNode warm = fact(u, product, "fact_03");
		assertThat(warm.path("content").asString()).isEqualTo("보온이 24시간 유지됩니다.");
		assertThat(warm.path("status").asString()).isEqualTo("PENDING");
		assertThat(warm.path("source").path("kind").asString()).isEqualTo("DOCUMENT");
		assertThat(warm.path("source").path("name").asString()).isEqualTo("소개서.txt");
		assertThat(warm.path("source").path("locator").asString()).isEqualTo("본문");
		assertThat(warm.path("source").path("quote").asString()).isEqualTo("보온이 24시간 유지됩니다.");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").size()).isEqualTo(4);
		String warmId = warm.path("id").asString();
		String colorId = fact(u, product, "fact_04").path("id").asString();

		// 3) 확정 대기는 글에 들어가지 않는다: 고를 수 없고, 제품 목록의 사실 수와 글의 사실 목록에도 없다
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG", "factCodes", List.of("fact_01", "fact_03")), product)
				.andExpect(status().isBadRequest());
		String brand = json(getAs(u, "/api/products/{id}", product)).path("product").path("brandId").asString();
		assertThat(json(getAs(u, "/api/brands/{id}/products", brand)).path(0).path("factCount").asInt()).isEqualTo(2);
		String early = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		drain();
		JsonNode earlyPage = json(getAs(u, "/api/pages/{id}", early));
		assertThat(earlyPage.path("facts").size()).isEqualTo(2);
		assertThat(earlyPage.toString()).doesNotContain("24시간");

		// 4) 값이 다르지 않은 사실은 바로 확정된다. 값이 다르면 409와 짝
		assertThat(json(postAs(u, "/api/facts/{id}/confirm", Map.of(), colorId).andExpect(status().isOk())).path("status").asString())
				.isEqualTo("CONFIRMED");
		JsonNode clashes = json(getAs(u, "/api/products/{id}/fact-clashes", product).andExpect(status().isOk()));
		assertThat(clashes.size()).isEqualTo(1);
		assertThat(clashes.path(0).path("pending").path("id").asString()).isEqualTo(warmId);
		assertThat(clashes.path(0).path("current").path("id").asString()).isEqualTo(oldId);
		assertThat(clashes.path(0).path("unit").asString()).isEqualTo("시간");
		assertThat(clashes.path(0).path("pendingValue").asString()).isEqualTo("24시간");
		assertThat(clashes.path(0).path("currentValue").asString()).isEqualTo("12시간");
		JsonNode refused = json(postAs(u, "/api/facts/{id}/confirm", Map.of(), warmId).andExpect(status().isConflict()));
		assertThat(refused.path("detail").asString()).isNotBlank();
		assertThat(refused.path("clashes").size()).isEqualTo(1);
		assertThat(refused.path("clashes").path(0).path("current").path("code").asString()).isEqualTo("fact_01");
		assertThat(fact(u, product, "fact_03").path("status").asString()).isEqualTo("PENDING");
		// 지금 값(12시간)이 든 받은 글은 아직 통과한다
		assertThat(review(u, product, "보온이 12시간이나 간대요.", false).path("passed").asBoolean()).isTrue();

		// 5) 새 값으로 바꾸기: 새 사실은 확정, 옛 사실은 이전 값
		postAs(u, "/api/facts/{id}/adopt", Map.of("replaces", colorId), warmId).andExpect(status().isBadRequest());
		postAs(u, "/api/facts/{id}/adopt", Map.of(), warmId).andExpect(status().isBadRequest());
		JsonNode adopted = json(postAs(u, "/api/facts/{id}/adopt", Map.of("replaces", oldId), warmId).andExpect(status().isOk()));
		assertThat(adopted.path("adopted").path("id").asString()).isEqualTo(warmId);
		assertThat(adopted.path("adopted").path("status").asString()).isEqualTo("CONFIRMED");
		assertThat(adopted.path("retired").path("status").asString()).isEqualTo("RETIRED");
		assertThat(adopted.path("retired").path("replacedBy").asString()).isEqualTo(warmId);
		assertThat(fact(u, product, "fact_01").path("replacedBy").asString()).isEqualTo(warmId);
		assertThat(json(getAs(u, "/api/products/{id}/fact-clashes", product)).size()).isZero();
		postAs(u, "/api/facts/{id}/confirm", Map.of(), oldId).andExpect(status().isConflict());
		postAs(u, "/api/facts/{id}/restore", Map.of(), warmId).andExpect(status().isConflict());

		// 6) 이전 값이 든 글은 검수에서 걸리고, 지금 값을 바꿀 값으로 알려 준다 (받은 글과 만든 글 모두)
		JsonNode stale = review(u, product, "보온이 12시간이나 간대요.", false);
		assertThat(stale.path("passed").asBoolean()).isFalse();
		assertThat(stale.path("findings").path(0).path("rule").asString()).isEqualTo("RETIRED_VALUE");
		assertThat(stale.path("findings").path(0).path("found").asString()).isEqualTo("12시간");
		assertThat(stale.path("findings").path(0).path("suggest").asString()).isEqualTo("24시간");
		// 이전 값은 고를 수 없고, 새로 만든 글에는 새 값이 들어간다
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG", "factCodes", List.of("fact_01")), product).andExpect(status().isBadRequest());
		String page = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		drain();
		JsonNode made = json(getAs(u, "/api/pages/{id}", page));
		assertThat(made.path("status").asString()).as(made.path("error").asString()).isEqualTo("DONE");
		assertThat(made.path("report").path("passed").asBoolean()).as(made.path("report").toString()).isTrue();
		assertThat(made.toString()).contains("24시간").doesNotContain("12시간");
		JsonNode edited = json(patchAs(u, page, Map.of("sectionIndex", 1, "blockIndex", 0, "text", "보온이 12시간 이어져요.")).andExpect(status().isOk()));
		assertThat(edited.path("report").path("passed").asBoolean()).isFalse();
		JsonNode finding = edited.path("report").path("findings").path(0);
		assertThat(finding.path("rule").asString()).isEqualTo("RETIRED_VALUE");
		assertThat(finding.path("severity").asString()).isEqualTo("FAIL");
		assertThat(finding.path("found").asString()).isEqualTo("12시간");
		assertThat(finding.path("suggest").asString()).isEqualTo("24시간");
		getAs(u, "/api/pages/{id}/export?format=md", page).andExpect(status().isConflict());

		// 7) 되돌리기: 이전 값은 다시 확정, 대신했던 사실은 확정 대기
		JsonNode restored = json(postAs(u, "/api/facts/{id}/restore", Map.of(), oldId).andExpect(status().isOk()));
		assertThat(restored.path("status").asString()).isEqualTo("CONFIRMED");
		assertThat(restored.path("replacedBy").isNull()).isTrue();
		assertThat(fact(u, product, "fact_03").path("status").asString()).isEqualTo("PENDING");
		assertThat(json(getAs(u, "/api/products/{id}/fact-clashes", product)).size()).isEqualTo(1);
		assertThat(review(u, product, "보온이 12시간이나 간대요.", false).path("passed").asBoolean()).isTrue();
		// 지금 값 유지: 확정 대기를 기존 삭제 경로로 버린다
		call(u, delete("/api/products/{id}/facts/{factId}", product, warmId)).andExpect(status().isNoContent());
		assertThat(json(getAs(u, "/api/products/{id}/fact-clashes", product)).size()).isZero();
	}

	@Test
	void deletingDocumentDeletesItsFactsAndBadFilesAreRefused() throws Exception {
		User u = newUser();
		String product = createProduct(u, "포근");
		addFact(u, product, "무게 280g", "실측");
		String docId = json(upload(u, product, "소개서.md", BROCHURE)).path("id").asString();
		drain();
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").size()).isEqualTo(3);
		// 확정한 사실도 그 문서에서 온 것이면 함께 지워진다
		postAs(u, "/api/facts/{id}/confirm", Map.of(), fact(u, product, "fact_02").path("id").asString()).andExpect(status().isOk());
		Path stored = Path.of("build/test-storage", u.id().toString(), "products", product, "documents", docId + ".md");
		assertThat(Files.exists(stored)).isTrue();

		call(u, delete("/api/documents/{id}", docId)).andExpect(status().isNoContent());
		JsonNode facts = json(getAs(u, "/api/products/{id}", product)).path("facts");
		assertThat(facts.size()).isEqualTo(1);
		assertThat(facts.path(0).path("content").asString()).isEqualTo("무게 280g");
		assertThat(json(getAs(u, "/api/products/{id}/documents", product)).size()).isZero();
		assertThat(Files.exists(stored)).isFalse();
		call(u, delete("/api/documents/{id}", docId)).andExpect(status().isNotFound());

		// 같은 문서를 다시 올려도 번호는 이어서 매긴다 (지운 번호를 다시 쓰지 않는다는 규칙은 가장 큰 번호 기준)
		upload(u, product, "소개서.md", BROCHURE).andExpect(status().isAccepted());
		drain();
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").size()).isEqualTo(3);

		// 받지 않는 형식·빈 파일은 400, 없는 제품은 404, 30MB를 넘으면 413
		upload(u, product, "소개서.hwp", BROCHURE).andExpect(status().isBadRequest());
		upload(u, product, "빈.txt", "").andExpect(status().isBadRequest());
		upload(u, UUID.randomUUID().toString(), "소개서.txt", BROCHURE).andExpect(status().isNotFound());
		call(null, multipart("/api/products/{id}/documents", product)
				.file(new MockMultipartFile("file", "a.txt", "text/plain", new byte[] { 65 }))).andExpect(status().isUnauthorized());
		JsonNode tooLarge = json(call(u, multipart("/api/products/{id}/documents", product)
				.file(new MockMultipartFile("file", "큰.pdf", "application/pdf", new byte[30 * 1024 * 1024 + 1]))).andExpect(status().is(413)));
		assertThat(tooLarge.path("detail").asString()).isEqualTo("문서가 너무 커요. 30MB까지 올릴 수 있어요");

		// 읽을 수 없는 문서는 다시 하지 않고 실패로 끝나며, 문구를 남긴다
		String broken = json(upload(u, product, "깨진.pdf", "PDF가 아닌 글")).path("id").asString();
		drain();
		JsonNode failed = json(getAs(u, "/api/products/{id}/documents", product)).path(0);
		assertThat(failed.path("id").asString()).isEqualTo(broken);
		assertThat(failed.path("status").asString()).isEqualTo("FAILED");
		assertThat(failed.path("error").asString()).contains("문서를 열지 못했어요");
		assertThat(failed.path("factCount").asInt()).isZero();
	}

	/**
	 * 다른 서버가 회수해 간 자료 읽기는 사실을 넣지도, 자료 상태를 바꾸지도 못한다.
	 * 전에는 늦게 깨어난 서버가 회수한 쪽이 끝낸 뒤에 같은 사실을 한 번 더 넣고 자료를 다시 저장했다
	 */
	@Test
	void reclaimedDocumentJobCannotSaveFacts() throws Exception {
		User u = newUser();
		String product = createProduct(u, "회수된 자료");
		UUID docId = UUID.fromString(json(upload(u, product, "소개서.txt", BROCHURE)).path("id").asString());
		UUID jobId = jdbc.sql("select id from jobs where payload->>'documentId' = :d").param("d", docId.toString()).query(UUID.class).single();
		UUID old = jdbc.sql("update jobs set status = 'RUNNING', claim_token = gen_random_uuid() where id = :id returning claim_token")
				.param("id", jobId).query(UUID.class).single();
		// 다른 서버가 회수했다 (표가 바뀌었다)
		jdbc.sql("update jobs set claim_token = gen_random_uuid() where id = :id").param("id", jobId).update();
		try {
			assertThatThrownBy(() -> ScopedValue.where(JobLease.CURRENT, new JobLease(jobId, old))
					.call(() -> readDocument.read(new UserId(u.id()), docId, stage -> {}))).isInstanceOf(JobLeaseLost.class);
			JsonNode doc = json(getAs(u, "/api/products/{id}/documents", product)).path(0);
			assertThat(doc.path("factCount").asInt()).isZero();
			assertThat(doc.path("status").asString()).isNotEqualTo("DONE");
		} finally {
			// 대기열은 모든 테스트가 같이 쓰므로 끝낸다
			jdbc.sql("update jobs set status = 'DONE' where id = :id").param("id", jobId).update();
		}
	}

	@Test
	void pageUsesOnlyChosenFactsAndCarriesRequiredNotices() throws Exception {
		User u = newUser();
		String product = createProduct(u, "고지");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addFact(u, product, "무게 280g", "실측");
		addFact(u, product, "용량 480ml", "실측");
		String brand = json(getAs(u, "/api/products/{id}", product)).path("product").path("brandId").asString();

		// 가게의 필수 고지: 저장·조회, 보내지 않은 수정은 그대로 둔다
		assertThat(json(getAs(u, "/api/brands/{id}", brand)).path("brand").path("requiredNotices").size()).isZero();
		JsonNode saved = json(putAs(u, "/api/brands/{id}", Map.of("name", "고지", "requiredNotices", List.of(" 부가세 10% 별도 ", "", "개인차가 있을 수 있어요")),
				brand).andExpect(status().isOk()));
		assertThat(saved.path("requiredNotices").size()).isEqualTo(2);
		assertThat(saved.path("requiredNotices").path(0).asString()).isEqualTo("부가세 10% 별도");
		putAs(u, "/api/brands/{id}", Map.of("name", "고지 가게"), brand).andExpect(status().isOk());
		assertThat(json(getAs(u, "/api/brands/{id}", brand)).path("brand").path("requiredNotices").size()).isEqualTo(2);
		assertThat(json(getAs(u, "/api/brands")).path(0).path("requiredNotices").path(1).asString()).isEqualTo("개인차가 있을 수 있어요");
		putAs(u, "/api/brands/{id}", Map.of("name", "고지", "requiredNotices", List.of("가".repeat(101))), brand).andExpect(status().isBadRequest());

		// 블로그: 고른 사실만 글에 들어가고, 고지는 마무리 구역 끝에 NOTICE 블록으로 붙는다
		var body = Map.of("kind", "BLOG", "factCodes", List.of("fact_01"), "notices", List.of("부가세 10% 별도", "개인차가 있을 수 있어요"));
		String id = json(postAs(u, "/api/products/{id}/pages", body, product).andExpect(status().isAccepted())).path("id").asString();
		drain();
		JsonNode page = json(getAs(u, "/api/pages/{id}", id));
		assertThat(page.path("status").asString()).as(page.path("error").asString()).isEqualTo("DONE");
		assertThat(page.path("report").path("passed").asBoolean()).as(page.path("report").toString()).isTrue();
		assertThat(page.path("sections").toString()).contains("12시간").doesNotContain("280g", "480ml", "fact_02", "fact_03");
		JsonNode last = page.path("sections").path(page.path("sections").size() - 1);
		assertThat(last.path("kind").asString()).isEqualTo("CLOSING");
		JsonNode blocks = last.path("blocks");
		assertThat(blocks.path(blocks.size() - 2).path("type").asString()).isEqualTo("NOTICE");
		assertThat(blocks.path(blocks.size() - 2).path("text").asString()).isEqualTo("부가세 10% 별도");
		assertThat(blocks.path(blocks.size() - 1).path("text").asString()).isEqualTo("개인차가 있을 수 있어요");
		assertThat(json(getAs(u, "/api/pages/{id}/export?format=md", id).andExpect(status().isOk())).path("content").asString())
				.contains("> 부가세 10% 별도");

		// 고지 블록을 지우면 MISSING_NOTICE로 실패한다
		int closing = page.path("sections").size() - 1;
		JsonNode removed = json(patchAs(u, id, Map.of("sectionIndex", closing, "blockIndex", blocks.size() - 2, "remove", true)).andExpect(status().isOk()));
		assertThat(removed.path("report").path("passed").asBoolean()).isFalse();
		assertThat(removed.path("report").path("findings").path(0).path("rule").asString()).isEqualTo("MISSING_NOTICE");
		assertThat(removed.path("report").path("findings").path(0).path("message").asString()).contains("부가세 10% 별도");

		// 상세페이지: 고지는 구매 안내 구역의 맨 앞에 들어가고 그림에도 나온다
		String detail = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL", "notices", List.of("부가세 10% 별도")), product))
				.path("id").asString();
		drain();
		JsonNode detailPage = json(getAs(u, "/api/pages/{id}", detail));
		assertThat(detailPage.path("report").path("passed").asBoolean()).as(detailPage.path("report").toString()).isTrue();
		JsonNode purchase = detailPage.path("sections").path(detailPage.path("sections").size() - 1);
		assertThat(purchase.path("kind").asString()).isEqualTo("PURCHASE");
		assertThat(purchase.path("blocks").path(0).path("type").asString()).isEqualTo("NOTICE");
		assertThat(purchase.path("blocks").path(1).path("type").asString()).isEqualTo("SPEC_ROW");
		assertThat(painted.getLast().draft().text()).contains("부가세 10% 별도");

		// 없는 번호, 너무 많은 고지는 400
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG", "factCodes", List.of("fact_99")), product).andExpect(status().isBadRequest());
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG", "notices", java.util.Collections.nCopies(11, "고지")), product)
				.andExpect(status().isBadRequest());
	}

	@Test
	void receivedTextIsReviewedAgainstConfirmedFactsWithoutSaving() throws Exception {
		User u = newUser();
		String product = createProduct(u, "검수");
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addFact(u, product, "무게 280g", "실측");

		JsonNode clean = review(u, product, "아침에 담은 커피가 12시간 뒤에도 따뜻했어요.\n가격은 29,000원이고 무게는 280g이에요.", false);
		assertThat(clean.path("passed").asBoolean()).as(clean.toString()).isTrue();
		assertThat(clean.path("findings").size()).isZero();

		JsonNode wrong = review(u, product, "무게는 300g이에요. 업계 최고의 텀블러예요!\nTODO 사진 넣기", true);
		assertThat(wrong.path("passed").asBoolean()).isFalse();
		List<String> rules = new ArrayList<>();
		wrong.path("findings").forEach(f -> rules.add(f.path("rule").asString()));
		assertThat(rules).containsExactly("NUMBER", "SUPERLATIVE", "LEFTOVER", "DISCLOSURE");
		JsonNode number = wrong.path("findings").path(0);
		assertThat(number.path("severity").asString()).isEqualTo("FAIL");
		assertThat(number.path("sentence").asString()).isEqualTo("무게는 300g이에요.");
		assertThat(number.path("found").asString()).isEqualTo("300g");
		assertThat(number.path("suggest").asString()).isEqualTo("280g");
		assertThat(number.path("message").asString()).isNotBlank();
		assertThat(wrong.path("findings").path(3).path("sentence").isNull()).isTrue();
		// 광고 표시 문구가 있으면 그 지적은 없다
		assertThat(review(u, product, "제품을 제공받아 쓴 후기예요. 무게는 280g이에요.", true).path("passed").asBoolean()).isTrue();

		// 저장하지 않는다: 글 목록은 비어 있다
		assertThat(json(getAs(u, "/api/products/{id}/pages", product)).size()).isZero();

		// 빈 글·2만 자 초과·확정 사실 없음은 400, 없는 제품은 404, 로그인 없으면 401
		postAs(u, "/api/products/{id}/text-reviews", Map.of("text", " "), product).andExpect(status().isBadRequest());
		postAs(u, "/api/products/{id}/text-reviews", Map.of("text", "가".repeat(20_001)), product).andExpect(status().isBadRequest());
		postAs(u, "/api/products/{id}/text-reviews", Map.of("text", "가".repeat(20_000)), product).andExpect(status().isOk());
		postAs(u, "/api/products/{id}/text-reviews", Map.of("text", "글"), createProduct(u, "빈 제품")).andExpect(status().isBadRequest());
		postAs(u, "/api/products/{id}/text-reviews", Map.of("text", "글"), UUID.randomUUID()).andExpect(status().isNotFound());
		postAs(null, "/api/products/{id}/text-reviews", Map.of("text", "글"), product).andExpect(status().isUnauthorized());
	}

	@Test
	void factSourceIsSavedForSalesPageCandidates() throws Exception {
		User u = newUser();
		String product = createProduct(u, "출처");
		var candidate = Map.of("content", "린넨 100% 원단", "evidence", "판매 페이지 표기: “소재 : 린넨 100%”",
				"source", Map.of("kind", "PAGE", "quote", "소재 : 린넨 100%"));
		JsonNode saved = json(postAs(u, "/api/products/{id}/facts", candidate, product).andExpect(status().isCreated()));
		assertThat(saved.path("code").asString()).isEqualTo("fact_01");
		assertThat(saved.path("status").asString()).isEqualTo("CONFIRMED");
		assertThat(saved.path("source").path("kind").asString()).isEqualTo("PAGE");
		assertThat(saved.path("source").path("quote").asString()).isEqualTo("소재 : 린넨 100%");
		// 주소를 보내지 않으면 제품의 판매 링크를 넣는다
		assertThat(saved.path("source").path("name").asString()).isEqualTo("https://example.com/shop");
		JsonNode photo = json(postAs(u, "/api/products/{id}/facts", Map.of("content", "단추 여밈", "source", Map.of("kind", "PHOTO")), product));
		assertThat(photo.path("source").path("kind").asString()).isEqualTo("PHOTO");
		assertThat(photo.path("source").path("name").isNull()).isTrue();
		// 문서 출처는 문서를 올려서만 만들어진다
		postAs(u, "/api/products/{id}/facts", Map.of("content", "가짜", "source", Map.of("kind", "DOCUMENT")), product).andExpect(status().isBadRequest());
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").size()).isEqualTo(2);
	}

	@Test
	void otherUsersGet404OnEveryNewApi() throws Exception {
		User owner = newUser();
		User other = newUser();
		String product = createProduct(owner, "내 것");
		addFact(owner, product, "보온 12시간", "자체 시험 결과");
		String docId = json(upload(owner, product, "소개서.txt", BROCHURE)).path("id").asString();
		drain();
		String oldId = fact(owner, product, "fact_01").path("id").asString();
		String warmId = fact(owner, product, "fact_02").path("id").asString();

		upload(other, product, "남의.txt", BROCHURE).andExpect(status().isNotFound());
		getAs(other, "/api/products/{id}/documents", product).andExpect(status().isNotFound());
		call(other, delete("/api/documents/{id}", docId)).andExpect(status().isNotFound());
		getAs(other, "/api/products/{id}/fact-clashes", product).andExpect(status().isNotFound());
		postAs(other, "/api/facts/{id}/confirm", Map.of(), warmId).andExpect(status().isNotFound());
		postAs(other, "/api/facts/{id}/adopt", Map.of("replaces", oldId), warmId).andExpect(status().isNotFound());
		postAs(other, "/api/facts/{id}/restore", Map.of(), oldId).andExpect(status().isNotFound());
		postAs(other, "/api/products/{id}/text-reviews", Map.of("text", "보온 12시간"), product).andExpect(status().isNotFound());
		postAs(other, "/api/products/{id}/pages", Map.of("kind", "BLOG", "notices", List.of("부가세 별도")), product).andExpect(status().isNotFound());
		// 남의 사실로 내 사실을 바꿀 수도 없다
		String mine = createProduct(other, "남의 것");
		addFact(other, mine, "보온 12시간", null);
		postAs(owner, "/api/facts/{id}/adopt", Map.of("replaces", fact(other, mine, "fact_01").path("id").asString()), warmId)
				.andExpect(status().isNotFound());

		// 주인의 것은 그대로다
		assertThat(json(getAs(owner, "/api/products/{id}/documents", product)).size()).isEqualTo(1);
		assertThat(fact(owner, product, "fact_02").path("status").asString()).isEqualTo("PENDING");
		assertThat(fact(owner, product, "fact_01").path("status").asString()).isEqualTo("CONFIRMED");
	}

	@Test
	void photoOfALabelIsReadByAiAndItsFactsSayTheyCameFromAnImage() throws Exception {
		User u = newUser();
		String product = createProduct(u, "라벨");
		call(u, multipart("/api/products/{id}/documents", product)
				.file(new MockMultipartFile("file", "뒷면 라벨.png", "image/png", Samples.photo(Color.WHITE, Color.BLACK))))
				.andExpect(status().isAccepted());
		drain();
		JsonNode done = json(getAs(u, "/api/products/{id}/documents", product)).path(0);
		assertThat(done.path("status").asString()).as(done.path("error").asString()).isEqualTo("DONE");
		assertThat(done.path("factCount").asInt()).isEqualTo(2);
		// 가짜 AI가 옮겨 적은 글에서 뽑은 사실은 인용 대조를 거치고, 근거 칸에 이미지에서 읽었다고 적힌다
		JsonNode weight = fact(u, product, "fact_01");
		assertThat(weight.path("content").asString()).isEqualTo("제품 무게는 250g입니다.");
		assertThat(weight.path("status").asString()).isEqualTo("PENDING");
		assertThat(weight.path("evidence").asString()).isEqualTo("올린 이미지에서 읽음 (사진)");
	}

	@Test
	void brandDocumentIsSortedIntoExistingAndNewProducts() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "온기로");
		String product = json(postAs(u, "/api/brands/{id}/products", Map.of("name", "온기로 텀블러"), brand)).path("product").path("id").asString();
		// 가격표 한 장에 이미 있는 제품, 새 제품, 브랜드 전체의 말이 섞여 있다
		String sheet = """
				온기로 텀블러 | 보온 12시간
				새 보틀 500ml | 가격 19,000원
				새 보틀 500ml | 무게 210g
				전 제품 3만원 이상 무료 배송
				""";
		String docId = json(call(u, multipart("/api/brands/{id}/documents", brand)
				.file(new MockMultipartFile("file", "가격표.txt", "text/plain", sheet.getBytes(StandardCharsets.UTF_8))))
				.andExpect(status().isAccepted())).path("id").asString();
		JsonNode queued = json(getAs(u, "/api/brands/{id}/documents", brand).andExpect(status().isOk())).path(0);
		assertThat(queued.path("id").asString()).isEqualTo(docId);
		assertThat(queued.path("status").asString()).isEqualTo("QUEUED");
		drain();

		JsonNode done = json(getAs(u, "/api/brands/{id}/documents", brand)).path(0);
		assertThat(done.path("status").asString()).as(done.path("error").asString()).isEqualTo("DONE");
		assertThat(done.path("factCount").asInt()).isEqualTo(3);
		assertThat(done.path("productCount").asInt()).isEqualTo(2);
		// 브랜드 문서는 제품의 문서 목록에 나오지 않는다
		assertThat(json(getAs(u, "/api/products/{id}/documents", product)).size()).isZero();

		// 이미 있는 제품에는 그 제품의 줄만 확정 대기로 들어간다
		JsonNode mine = fact(u, product, "fact_01");
		assertThat(mine.path("content").asString()).isEqualTo("온기로 텀블러 | 보온 12시간");
		assertThat(mine.path("status").asString()).isEqualTo("PENDING");
		assertThat(mine.path("source").path("name").asString()).isEqualTo("가격표.txt");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").size()).isEqualTo(1);

		// 없던 제품은 새로 만들고 그 제품의 줄을 넣는다. 제품이 정해지지 않은 줄은 버린다
		JsonNode list = json(getAs(u, "/api/brands/{brandId}/products", brand));
		assertThat(list.size()).isEqualTo(2);
		String bottle = null;
		for (JsonNode p : list) if (p.path("name").asString().equals("새 보틀 500ml")) bottle = p.path("id").asString();
		assertThat(bottle).isNotNull();
		// 새 제품의 가격 칸은 문서의 가격 사실로 채운다
		for (JsonNode p : list) if (p.path("id").asString().equals(bottle)) assertThat(p.path("price").asString()).isEqualTo("19,000원");
		JsonNode facts = json(getAs(u, "/api/products/{id}", bottle)).path("facts");
		assertThat(facts.size()).isEqualTo(2);
		assertThat(facts.path(0).path("status").asString()).isEqualTo("PENDING");

		// 문서를 지우면 그 문서에서 온 사실이 모든 제품에서 지워진다 (만든 제품은 남는다)
		call(u, delete("/api/documents/{id}", docId)).andExpect(status().isNoContent());
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("facts").size()).isZero();
		assertThat(json(getAs(u, "/api/products/{id}", bottle)).path("facts").size()).isZero();
		assertThat(json(getAs(u, "/api/brands/{id}/documents", brand)).size()).isZero();

		// 남의 브랜드에는 올리거나 볼 수 없다
		User other = newUser();
		getAs(other, "/api/brands/{id}/documents", brand).andExpect(status().isNotFound());
		call(other, multipart("/api/brands/{id}/documents", brand)
				.file(new MockMultipartFile("file", "a.txt", "text/plain", "가격 1,000원".getBytes(StandardCharsets.UTF_8))))
				.andExpect(status().isNotFound());
	}

	private ResultActions upload(User user, String productId, String name, String text) throws Exception {
		return call(user, multipart("/api/products/{id}/documents", productId)
				.file(new MockMultipartFile("file", name, "text/plain", text.getBytes(StandardCharsets.UTF_8))));
	}

	private JsonNode review(User user, String productId, String text, boolean sponsored) throws Exception {
		return json(postAs(user, "/api/products/{id}/text-reviews", Map.of("text", text, "sponsored", sponsored), productId)
				.andExpect(status().isOk()));
	}

	/** 제품 조회 응답에서 번호로 사실을 찾는다 */
	private JsonNode fact(User user, String productId, String code) throws Exception {
		for (JsonNode f : json(getAs(user, "/api/products/{id}", productId)).path("facts")) {
			if (f.path("code").asString().equals(code)) return f;
		}
		throw new AssertionError("사실이 없음: " + code);
	}

	private ResultActions patchAs(User user, String id, Map<String, Object> body) throws Exception {
		return call(user, patch("/api/pages/{id}/blocks", id).contentType(MediaType.APPLICATION_JSON)
				.content(mapper.writeValueAsString(new HashMap<>(body))));
	}

	/** 대기열은 모든 테스트가 같이 쓰므로, 남은 작업까지 전부 처리한다 */
	private void drain() {
		while (worker.runOnce()) {
		}
	}
}
