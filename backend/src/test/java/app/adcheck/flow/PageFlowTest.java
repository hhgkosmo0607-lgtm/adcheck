package app.adcheck.flow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.net.URI;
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

import app.adcheck.page.application.port.PagePainter;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.platform.job.PermanentJobFailure;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.UserId;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;
import app.adcheck.support.Samples;

/**
 * 블로그 글·상세페이지 흐름 (가짜 AI·가짜 렌더러): 요청 → 작업 처리 → 조회 → 블록 고치기 → 내보내기(통과·409) → 삭제,
 * 그리고 다른 사용자는 볼 수 없는지.
 */
@IntegrationTest
@Import(PageFlowTest.FakeAi.class)
class PageFlowTest extends ApiTest {

	@TestConfiguration
	static class FakeAi {
		@Bean
		@Primary
		LlmClient demoLlm() {
			return new DemoLlmClient();
		}
	}

	@MockitoBean
	PagePainter painter;

	@Autowired
	JobWorker worker;

	@Autowired
	app.adcheck.platform.storage.FileStorage files;

	@Autowired
	AiUsageStore usage;

	@Autowired
	JdbcClient jdbc;

	final List<PagePainter.Sheet> painted = new ArrayList<>();

	@BeforeEach
	void fakePainter() {
		doAnswer(inv -> {
			painted.add(inv.getArgument(0));
			return List.of(Samples.photo(Color.ORANGE, Color.WHITE), Samples.photo(Color.WHITE, Color.GRAY));
		}).when(painter).paint(any());
	}

	@Test
	void blogIsWrittenEditedExportedAndDeleted() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "온기로");

		// 1) 요청하면 바로 번호를 주고, 제작은 작업이 한다
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG", "tone", "담백하게"), product)
				.andExpect(status().isAccepted())).path("id").asString();
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("status").asString()).isEqualTo("QUEUED");
		getAs(u, "/api/pages/{id}/export?format=md", id).andExpect(status().isConflict());
		drain();

		// 2) 조회: 구역·블록·근거 번호·사실 목록·검수 결과
		JsonNode page = json(getAs(u, "/api/pages/{id}", id).andExpect(status().isOk()));
		assertThat(page.path("status").asString()).as(page.path("error").asString()).isEqualTo("DONE");
		assertThat(page.path("kind").asString()).isEqualTo("BLOG");
		assertThat(page.path("locale").asString()).isEqualTo("ko");
		assertThat(page.path("productId").asString()).isEqualTo(product);
		assertThat(page.path("stage").isNull()).isTrue();
		assertThat(page.path("title").asString()).isEqualTo("온기로 텀블러 이야기");
		assertThat(kinds(page)).containsExactly("INTRO", "BODY", "BODY", "BODY", "CLOSING");
		JsonNode firstBody = page.path("sections").path(1);
		assertThat(firstBody.path("heading").asString()).isEqualTo("보온 12시간");
		assertThat(firstBody.path("photoUrl").isNull()).isTrue();
		assertThat(page.path("sections").get(0).path("stockPhoto").isNull()).isTrue();
		assertThat(firstBody.path("stockPhoto").path("stock").asBoolean()).isTrue();
		assertThat(firstBody.path("stockPhoto").path("imageUrl").asString()).startsWith("/examples/photos/");
		String stock = "/api/pages/{id}/sections/{index}/stock-photo";
		postAs(u, stock, Map.of(), id, 0).andExpect(status().isBadRequest());
		postAs(newUser(), stock, Map.of(), id, 1).andExpect(status().isNotFound());
		var changed = json(postAs(u, stock, Map.of(), id, 1).andExpect(status().isOk())).path("sections").get(1);
		assertThat(changed.path("stockPhoto").path("providerPhotoId")).isNotEqualTo(firstBody.path("stockPhoto").path("providerPhotoId"));
		var cleared = json(putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of(), id, 1).andExpect(status().isOk()));
		assertThat(cleared.path("sections").get(1).path("stockPhoto").isNull()).isTrue();
		assertThat(firstBody.path("blocks").path(0).path("type").asString()).isEqualTo("TEXT");
		assertThat(firstBody.path("blocks").path(0).path("factIds").path(0).asString()).isEqualTo("fact_01");
		assertThat(page.path("facts").path(0).path("code").asString()).isEqualTo("fact_01");
		assertThat(page.path("facts").path(0).path("content").asString()).isEqualTo("보온 12시간");
		assertThat(page.path("facts").path(0).path("evidence").asString()).isEqualTo("자체 시험 결과");
		assertThat(page.path("report").path("passed").asBoolean()).isTrue();
		assertThat(page.path("report").path("findings").size()).isZero();
		assertThat(page.path("dropped").size()).isZero();
		assertThat(page.path("images").size()).isZero();
		assertThat(painted).isEmpty();
		// AI 사용량: 쓰기와 의미 검수
		assertThat(usage.list(new UserId(u.id()), null, null)).hasSize(2);

		// 3) 목록 (최신순)
		String second = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		JsonNode list = json(getAs(u, "/api/products/{id}/pages", product).andExpect(status().isOk()));
		assertThat(list.size()).isEqualTo(2);
		assertThat(list.path(0).path("id").asString()).isEqualTo(second);
		assertThat(list.path(0).path("passed").asBoolean()).isFalse();
		assertThat(list.path(1).path("id").asString()).isEqualTo(id);
		assertThat(list.path(1).path("kind").asString()).isEqualTo("BLOG");
		assertThat(list.path(1).path("status").asString()).isEqualTo("DONE");
		assertThat(list.path(1).path("title").asString()).isEqualTo("온기로 텀블러 이야기");
		assertThat(list.path(1).path("passed").asBoolean()).isTrue();
		assertThat(list.path(1).path("createdAt").asString()).isNotBlank();
		// 만드는 중인 글은 고칠 수 없다
		patchAs(u, second, Map.of("sectionIndex", 0, "blockIndex", 0, "text", "고친 글")).andExpect(status().isConflict());
		drain();

		// 4) 블록을 사실과 다른 숫자로 고치면 검수에 걸리고, 내보내기가 막힌다
		JsonNode wrong = json(patchAs(u, id, Map.of("sectionIndex", 1, "blockIndex", 0, "text", "보온이 10시간 이어져요."))
				.andExpect(status().isOk()));
		assertThat(wrong.path("sections").path(1).path("blocks").path(0).path("text").asString()).isEqualTo("보온이 10시간 이어져요.");
		assertThat(wrong.path("report").path("passed").asBoolean()).isFalse();
		JsonNode finding = wrong.path("report").path("findings").path(0);
		assertThat(finding.path("rule").asString()).isEqualTo("NUMBER");
		assertThat(finding.path("severity").asString()).isEqualTo("FAIL");
		assertThat(finding.path("sectionIndex").asInt()).isEqualTo(1);
		assertThat(finding.path("blockIndex").asInt()).isZero();
		assertThat(finding.path("found").asString()).isEqualTo("10시간");
		assertThat(finding.path("suggest").asString()).isEqualTo("12시간");
		assertThat(finding.path("message").asString()).contains("10시간");
		getAs(u, "/api/pages/{id}/export?format=md", id).andExpect(status().isConflict());
		assertThat(json(getAs(u, "/api/products/{id}/pages", product)).path(1).path("passed").asBoolean()).isFalse();

		// 5) 바꿀 값으로 고치면 통과하고 내보낼 수 있다
		JsonNode fixed = json(patchAs(u, id, Map.of("sectionIndex", 1, "blockIndex", 0, "text", "보온이 12시간 이어져요.")));
		assertThat(fixed.path("report").path("passed").asBoolean()).isTrue();
		JsonNode md = json(getAs(u, "/api/pages/{id}/export?format=md", id).andExpect(status().isOk()));
		assertThat(md.path("format").asString()).isEqualTo("md");
		assertThat(md.path("content").asString()).startsWith("# 온기로 텀블러 이야기\n").contains("## 보온 12시간", "보온이 12시간 이어져요.");
		JsonNode html = json(getAs(u, "/api/pages/{id}/export?format=html", id).andExpect(status().isOk()));
		assertThat(html.path("format").asString()).isEqualTo("html");
		assertThat(html.path("content").asString()).contains("<h2>보온 12시간</h2>", "<p>보온이 12시간 이어져요.</p>");
		getAs(u, "/api/pages/{id}/export?format=pdf", id).andExpect(status().isBadRequest());

		// 6) 블록 지우기: 하나뿐인 블록을 지우면 구역도 사라진다
		JsonNode removed = json(patchAs(u, id, Map.of("sectionIndex", 1, "blockIndex", 0, "remove", true)).andExpect(status().isOk()));
		assertThat(kinds(removed)).containsExactly("INTRO", "BODY", "BODY", "CLOSING");
		patchAs(u, id, Map.of("sectionIndex", 9, "blockIndex", 0, "text", "없는 자리")).andExpect(status().isBadRequest());
		patchAs(u, id, Map.of("sectionIndex", 0, "blockIndex", 0)).andExpect(status().isBadRequest());
		// 다 만든 글은 다시 만들기 대상이 아니다
		postAs(u, "/api/pages/{id}/retry", Map.of(), id).andExpect(status().isConflict());

		// 7) 삭제
		call(u, delete("/api/pages/{id}", id)).andExpect(status().isNoContent());
		getAs(u, "/api/pages/{id}", id).andExpect(status().isNotFound());
		call(u, delete("/api/pages/{id}", id)).andExpect(status().isNotFound());
		assertThat(json(getAs(u, "/api/products/{id}/pages", product)).size()).isEqualTo(1);
	}

	@Test
	void detailPageIsPaintedAndRepaintedAfterEdit() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "포근");
		call(u, multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Samples.photo(Color.WHITE, Color.GRAY)))).andExpect(status().isCreated());

		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL", "includePrice", true, "mustInclude", "11월 30일까지 무료배송"),
				product).andExpect(status().isAccepted())).path("id").asString();
		drain();

		JsonNode page = json(getAs(u, "/api/pages/{id}", id));
		assertThat(page.path("status").asString()).as(page.path("error").asString()).isEqualTo("DONE");
		assertThat(kinds(page)).containsExactly("HERO", "FEATURE", "FEATURE", "FEATURE", "HOWTO", "PURCHASE");
		// 대표 구역이 제품 사진을 받고, 주소는 카드 이미지처럼 서명이 붙은 주소다
		assertThat(page.path("sections").path(0).path("photoUrl").asString()).contains("/api/public/files/", "sig=");
		assertThat(page.path("sections").path(1).path("photoUrl").isNull()).isTrue();
		// 구매 안내는 제품 정보로 코드가 채운다
		JsonNode purchase = page.path("sections").path(5).path("blocks");
		assertThat(purchase.path(0).path("type").asString()).isEqualTo("SPEC_ROW");
		assertThat(purchase.path(0).path("text").asString()).isEqualTo("제품|포근 텀블러");
		assertThat(purchase.path(1).path("text").asString()).isEqualTo("가격|29,000원");
		assertThat(purchase.path(2).path("text").asString()).isEqualTo("구매처|https://example.com/shop");
		assertThat(page.path("report").path("passed").asBoolean()).isTrue();
		assertThat(page.path("images").size()).isEqualTo(2);
		String image = page.path("images").path(0).asString();
		// 시도마다 새 폴더에 그린다: {사용자}/pages/{글}/{시도}/detail-01.jpg
		assertThat(image).contains("/api/public/files/" + u.id() + "/pages/" + id + "/").contains("/detail-01.jpg");
		// 서명 주소로 이미지를 받을 수 있다
		URI uri = URI.create(image);
		mvc.perform(get(uri.getRawPath() + "?" + uri.getRawQuery())).andExpect(status().isOk());
		assertThat(painted).singleElement().satisfies(sheet -> {
			assertThat(sheet.brand()).isEqualTo("포근");
			assertThat(sheet.photos()).hasSize(1);
		});

		// 고치면 이미지도 다시 그린다
		JsonNode edited = json(patchAs(u, id, Map.of("sectionIndex", 0, "blockIndex", 0, "text", "매일 곁에 두는 텀블러")).andExpect(status().isOk()));
		assertThat(edited.path("images").size()).isEqualTo(2);
		verify(painter, times(2)).paint(any());
		// 저장한 뒤 예전 이미지는 지운다
		String oldPath = URI.create(image).getRawPath().substring("/api/public/files/".length());
		assertThatThrownBy(() -> files.get(oldPath)).as("예전 이미지").isInstanceOf(RuntimeException.class);
		assertThat(painted.getLast().draft().sections().getFirst().blocks().getFirst().text()).isEqualTo("매일 곁에 두는 텀블러");

		// 내보내기: 자사몰에 붙이는 한 덩어리 HTML (사진은 공개 주소)
		String html = json(getAs(u, "/api/pages/{id}/export?format=html", id).andExpect(status().isOk())).path("content").asString();
		assertThat(html).startsWith("<div style=\"max-width:860px").contains("<img src=\"", "/api/public/files/", "매일 곁에 두는 텀블러", "29,000원")
				.doesNotContain("<style");

		// 가격을 빼고 만들면 구매 안내에 가격이 없다
		String noPrice = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL", "includePrice", false), product)).path("id").asString();
		drain();
		assertThat(json(getAs(u, "/api/pages/{id}", noPrice)).toString()).doesNotContain("가격|");
	}

	@Test
	void detailSectionsCanBeReorderedRemovedAndGivenOtherPhotos() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "구역");
		String first = uploadPhoto(u, product, Color.WHITE);
		String second = uploadPhoto(u, product, Color.ORANGE);
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL", "notices", List.of("교환·반품은 7일 안에 할 수 있어요")),
				product)).path("id").asString();
		drain();
		JsonNode page = json(getAs(u, "/api/pages/{id}", id));
		assertThat(page.path("status").asString()).as(page.path("error").asString()).isEqualTo("DONE");
		assertThat(kinds(page)).containsExactly("HERO", "FEATURE", "FEATURE", "FEATURE", "HOWTO", "PURCHASE");
		// 바꿀 수 있는 사진 목록(제품 사진 순서)과 구역마다 지금 붙은 사진
		assertThat(page.path("photos").size()).isEqualTo(2);
		assertThat(page.path("photos").path(0).path("id").asString()).isEqualTo(first);
		assertThat(page.path("photos").path(0).path("url").asString()).contains("/api/public/files/", "sig=");
		assertThat(page.path("sections").path(0).path("photoId").asString()).isEqualTo(first);
		assertThat(page.path("sections").path(1).path("photoId").asString()).isEqualTo(second);
		assertThat(page.path("sections").path(2).path("photoId").isNull()).isTrue();
		String secondHeading = page.path("sections").path(2).path("heading").asString();
		int paints = painted.size();

		// 1) 순서 바꾸기: 2번 구역을 1번 자리로. 검수를 다시 하고 다시 그린다
		JsonNode moved = json(putAs(u, "/api/pages/{id}/sections/order", Map.of("order", List.of(0, 2, 1, 3, 4, 5)), id)
				.andExpect(status().isOk()));
		assertThat(moved.path("sections").path(1).path("heading").asString()).isEqualTo(secondHeading);
		assertThat(moved.path("sections").path(2).path("photoId").asString()).isEqualTo(second);
		assertThat(moved.path("report").path("passed").asBoolean()).isTrue();
		assertThat(painted).hasSize(paints + 1);
		assertThat(painted.getLast().draft().sections().get(1).heading()).isEqualTo(secondHeading);
		putAs(u, "/api/pages/{id}/sections/order", Map.of("order", List.of(0, 1, 2)), id).andExpect(status().isBadRequest());
		putAs(u, "/api/pages/{id}/sections/order", Map.of("order", List.of(0, 0, 1, 2, 3, 4)), id).andExpect(status().isBadRequest());

		// 2) 구역 지우기: 사용법은 지우고, 필수 고지가 든 구매 안내는 지우지 않는다
		JsonNode removed = json(call(u, delete("/api/pages/{id}/sections/{index}", id, 4)).andExpect(status().isOk()));
		assertThat(kinds(removed)).containsExactly("HERO", "FEATURE", "FEATURE", "FEATURE", "PURCHASE");
		call(u, delete("/api/pages/{id}/sections/{index}", id, 4)).andExpect(status().isBadRequest());
		call(u, delete("/api/pages/{id}/sections/{index}", id, 9)).andExpect(status().isBadRequest());

		// 3) 사진 바꾸기·빼기. 이 제품의 사진이 아니면 400
		JsonNode swapped = json(putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of("photoId", first), id, 2).andExpect(status().isOk()));
		assertThat(swapped.path("sections").path(2).path("photoId").asString()).isEqualTo(first);
		assertThat(swapped.path("sections").path(2).path("photoUrl").asString()).contains("/api/public/files/");
		assertThat(painted.getLast().photos()).containsKey(UUID.fromString(first));
		JsonNode cleared = json(putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of(), id, 0).andExpect(status().isOk()));
		assertThat(cleared.path("sections").path(0).path("photoId").isNull()).isTrue();
		assertThat(cleared.path("sections").path(0).path("photoUrl").isNull()).isTrue();
		putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of("photoId", UUID.randomUUID().toString()), id, 1).andExpect(status().isBadRequest());
		putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of("photoId", first), id, 9).andExpect(status().isBadRequest());

		// 4) 저장된 글도 바뀌었다
		JsonNode saved = json(getAs(u, "/api/pages/{id}", id));
		assertThat(kinds(saved)).containsExactly("HERO", "FEATURE", "FEATURE", "FEATURE", "PURCHASE");
		assertThat(saved.path("sections").path(2).path("photoId").asString()).isEqualTo(first);

		// 5) 블로그도 제품 순서대로 붙이고 바꾸거나 뺀다. 남의 글은 404
		String blog = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		drain();
		var post = json(getAs(u, "/api/pages/{id}", blog));
		assertThat(post.path("photos").size()).isEqualTo(2);
		assertThat(post.path("sections").get(0).path("photoId").asString()).isEqualTo(first);
		assertThat(post.path("sections").get(1).path("photoId").asString()).isEqualTo(second);
		for (String format : List.of("html", "md"))
			assertThat(json(getAs(u, "/api/pages/{id}/export?format=" + format, blog)).path("content").asString()).contains("/api/public/files/", "sig=");
		putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of("photoId", second), blog, 0).andExpect(status().isOk());
		putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of(), blog, 0).andExpect(status().isOk());
		putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of("photoId", UUID.randomUUID()), blog, 0).andExpect(status().isBadRequest());
		var replaced = json(putAs(u, "/api/pages/{id}/sections/{index}/photo", Map.of("photoId", first), blog, 2).andExpect(status().isOk()));
		assertThat(replaced.path("sections").get(2).path("stockPhoto").isNull()).isTrue();
		postAs(u, "/api/pages/{id}/sections/{index}/stock-photo", Map.of(), blog, 2).andExpect(status().isBadRequest());
		JsonNode blogMoved = json(putAs(u, "/api/pages/{id}/sections/order", Map.of("order", List.of(1, 0, 2, 3, 4)), blog).andExpect(status().isOk()));
		assertThat(kinds(blogMoved)).containsExactly("BODY", "INTRO", "BODY", "BODY", "CLOSING");
		User other = newUser();
		putAs(other, "/api/pages/{id}/sections/order", Map.of("order", List.of(0, 1, 2, 3, 4)), id).andExpect(status().isNotFound());
		call(other, delete("/api/pages/{id}/sections/{index}", id, 0)).andExpect(status().isNotFound());
		putAs(other, "/api/pages/{id}/sections/{index}/photo", Map.of(), id, 0).andExpect(status().isNotFound());
	}

	@Test
	void failedPageCanBeRetried() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "다시");
		doThrow(new PermanentJobFailure("상세페이지를 그리지 못했습니다", null)).when(painter).paint(any());
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product)).path("id").asString();
		drain();
		JsonNode failed = json(getAs(u, "/api/pages/{id}", id));
		assertThat(failed.path("status").asString()).isEqualTo("FAILED");
		assertThat(failed.path("error").asString()).isEqualTo("상세페이지를 그리지 못했습니다");
		getAs(u, "/api/pages/{id}/export?format=html", id).andExpect(status().isConflict());

		fakePainter();
		assertThat(json(postAs(u, "/api/pages/{id}/retry", Map.of(), id).andExpect(status().isAccepted())).path("id").asString()).isEqualTo(id);
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("status").asString()).isEqualTo("QUEUED");
		drain();
		JsonNode done = json(getAs(u, "/api/pages/{id}", id));
		assertThat(done.path("status").asString()).isEqualTo("DONE");
		assertThat(done.path("error").isNull()).isTrue();
		assertThat(done.path("images").size()).isEqualTo(2);
	}

	/** 업종을 고르면 그 업종의 구역 구성으로 만든다. 블로그는 업종을 무시한다 */
	@Test
	void detailPageFollowsTheChosenCategoryLayout() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "옷장");
		var lines = List.of(Map.of("label", "총장", "value", "68cm"), Map.of("label", "가슴단면", "value", "54cm"),
				Map.of("label", "소재", "value", "면 100%"));
		putAs(u, "/api/products/{id}/specs", Map.of("lines", lines), product).andExpect(status().isOk());

		String clothing = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL", "category", "CLOTHING"), product)
				.andExpect(status().isAccepted())).path("id").asString();
		drain();
		JsonNode page = json(getAs(u, "/api/pages/{id}", clothing));
		assertThat(page.path("status").asString()).as(page.path("error").asString()).isEqualTo("DONE");
		assertThat(page.path("category").asString()).isEqualTo("CLOTHING");
		assertThat(kinds(page)).containsExactly("HERO", "FEATURE", "FEATURE", "FEATURE", "FIT", "SIZE", "SPECS", "CARE", "PURCHASE");
		// 화면에 보일 이름은 서버가 함께 보낸다 (화면은 따로 이름표를 두지 않는다)
		assertThat(page.path("categoryLabel").asString()).isEqualTo("의류");
		assertThat(page.path("sections").findValuesAsString("label")).containsExactly("첫 화면", "특징", "특징", "특징", "핏·소재", "사이즈",
				"상세 정보", "세탁·관리", "구매 안내");
		JsonNode categories = json(getAs(u, "/api/pages/categories"));
		assertThat(categories.findValuesAsString("kind")).containsExactly("GENERAL", "CLOTHING", "COSMETICS", "FOOD");
		assertThat(categories.findValuesAsString("label")).containsExactly("일반", "의류", "화장품", "식품");
		assertThat(categories.path(1).path("hint").asString()).isEqualTo("특징 · 핏·소재 · 사이즈 표 · 세탁·관리");
		// 치수 줄은 사이즈 표로, 나머지는 상세 정보로 (코드가 옮긴다)
		assertThat(page.path("sections").path(5).path("blocks").findValuesAsString("text")).containsExactly("총장|68cm", "가슴단면|54cm");
		assertThat(page.path("sections").path(6).path("blocks").findValuesAsString("text")).containsExactly("소재|면 100%");
		assertThat(page.path("report").path("passed").asBoolean()).isTrue();

		// 화장품: 전성분 사실은 코드가 그대로 옮기고, 공통 사용상 주의사항을 필수 고지로 붙인다
		addFact(u, product, "전성분: 정제수, 글리세린, 1,2-헥산다이올", null);
		String cosmetics = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL", "category", "COSMETICS"), product))
				.path("id").asString();
		drain();
		JsonNode beauty = json(getAs(u, "/api/pages/{id}", cosmetics));
		assertThat(beauty.path("status").asString()).as(beauty.path("error").asString()).isEqualTo("DONE");
		assertThat(beauty.path("category").asString()).isEqualTo("COSMETICS");
		assertThat(kinds(beauty)).containsSubsequence("HERO", "INGREDIENTS", "HOWTO", "INGREDIENT_LIST", "SPECS", "PURCHASE")
				.doesNotContain("SIZE", "FIT", "CARE");
		JsonNode list = beauty.path("sections").path(kinds(beauty).indexOf("INGREDIENT_LIST")).path("blocks").path(0);
		assertThat(list.path("text").asString()).isEqualTo("정제수, 글리세린, 1,2-헥산다이올");
		assertThat(list.path("factIds").path(0).asString()).isEqualTo("fact_04");
		JsonNode purchase = beauty.path("sections").path(kinds(beauty).size() - 1).path("blocks");
		assertThat(purchase.findValuesAsString("type")).startsWith("NOTICE", "NOTICE", "NOTICE");
		assertThat(purchase.path(1).path("text").asString()).isEqualTo("상처가 있는 부위 등에는 사용을 자제할 것");
		assertThat(beauty.path("report").path("passed").asBoolean()).isTrue();
		// 고지가 든 구매 안내 구역은 지울 수 없다
		call(u, delete("/api/pages/{id}/sections/{index}", cosmetics, kinds(beauty).size() - 1)).andExpect(status().isBadRequest());

		// 업종을 고르지 않으면 제품 장르로 정한다 (장르가 없으면 일반). 블로그는 업종이 없다
		String general = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product)).path("id").asString();
		String blog = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG", "category", "COSMETICS"), product)).path("id").asString();
		drain();
		JsonNode plain = json(getAs(u, "/api/pages/{id}", general));
		assertThat(plain.path("category").asString()).isEqualTo("GENERAL");
		assertThat(kinds(plain)).doesNotContain("SIZE", "INGREDIENT_LIST").endsWith("SPECS", "HOWTO", "PURCHASE");
		JsonNode blogPage = json(getAs(u, "/api/pages/{id}", blog));
		assertThat(blogPage.path("category").isNull()).isTrue();
		assertThat(blogPage.path("categoryLabel").isNull()).isTrue();
		assertThat(blogPage.path("sections").path(0).path("label").asString()).isEqualTo("도입");
		assertThat(blogPage.toString()).doesNotContain("전문의");
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL", "category", "UNKNOWN"), product).andExpect(status().isBadRequest());
	}

	@Test
	void rememberedFoodGenreSuppliesDetailCategoryAndFoodNotice() throws Exception {
		User u = newUser();
		String brand = createBrand(u, "볕담");
		String product = json(postAs(u, "/api/brands/{id}/products", Map.of("name", "볶은 보리차", "price", "9,000원"), brand))
				.path("product").path("id").asString();
		addFact(u, product, "구수한 맛", "제품 포장");
		addFact(u, product, "원재료: 보리", "제품 포장");
		addFact(u, product, "영양성분: 열량 5kcal", "제품 포장");
		JsonNode ad = json(postAs(u, "/api/requests", Map.of("productId", product, "goal", "PURCHASE", "keyFactId", "fact_01", "genre", "FOOD")));
		assertThat(ad.path("brief").path("template").asString()).isEqualTo("MIXED");
		assertThat(json(getAs(u, "/api/products/{id}", product)).path("detailCategory").asString()).isEqualTo("FOOD");
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "DETAIL"), product)).path("id").asString();
		drain();
		var page = json(getAs(u, "/api/pages/{id}", id));
		assertThat(page.path("categoryLabel").asString()).isEqualTo("식품");
		assertThat(kinds(page)).containsSubsequence("HERO", "FEATURE", "RAW_MATERIALS", "NUTRITION", "HOWTO", "PURCHASE");
		assertThat(page.path("sections").findValuesAsString("label")).contains("원재료", "영양정보", "먹는 법·보관");
		int last = kinds(page).size() - 1;
		var notice = page.path("sections").path(last).path("blocks").path(0);
		assertThat(notice.path("type").asString()).isEqualTo("NOTICE");
		assertThat(notice.path("text").asString()).isEqualTo("소비기한·보관 방법은 제품 표시를 확인해 주세요.");
		assertThat(page.path("report").path("passed").asBoolean()).isTrue();
		call(u, delete("/api/pages/{id}/sections/{index}", id, last)).andExpect(status().isBadRequest());
	}

	@Test
	void badRequestsAreRejected() throws Exception {
		User u = newUser();
		String empty = createProduct(u, "빈 제품");
		// 사실이 없으면 만들 수 없다
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), empty).andExpect(status().isBadRequest());
		String product = productWithFacts(u, "검사");
		postAs(u, "/api/products/{id}/pages", Map.of(), product).andExpect(status().isBadRequest());
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG", "mustInclude", "가".repeat(501)), product).andExpect(status().isBadRequest());
		postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), UUID.randomUUID()).andExpect(status().isNotFound());
		getAs(u, "/api/pages/{id}", UUID.randomUUID()).andExpect(status().isNotFound());
		getAs(null, "/api/pages/{id}", UUID.randomUUID()).andExpect(status().isUnauthorized());
	}

	@Test
	void otherUsersCannotSeeOrChangeThePage() throws Exception {
		User owner = newUser();
		User other = newUser();
		String product = productWithFacts(owner, "내 것");
		String id = json(postAs(owner, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		drain();

		getAs(other, "/api/pages/{id}", id).andExpect(status().isNotFound());
		getAs(other, "/api/pages/{id}/export?format=md", id).andExpect(status().isNotFound());
		getAs(other, "/api/products/{id}/pages", product).andExpect(status().isNotFound());
		postAs(other, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product).andExpect(status().isNotFound());
		patchAs(other, id, Map.of("sectionIndex", 0, "blockIndex", 0, "text", "남이 고친 글")).andExpect(status().isNotFound());
		postAs(other, "/api/pages/{id}/retry", Map.of(), id).andExpect(status().isNotFound());
		call(other, delete("/api/pages/{id}", id)).andExpect(status().isNotFound());

		// 주인의 글은 그대로다
		JsonNode mine = json(getAs(owner, "/api/pages/{id}", id).andExpect(status().isOk()));
		assertThat(mine.path("status").asString()).isEqualTo("DONE");
		assertThat(mine.toString()).doesNotContain("남이 고친 글");
	}

	/** 원본(금지 표현·사실)을 바로잡은 뒤 글은 그대로 두고 지금 사실로 다시 검수한다. AI도 크레딧도 쓰지 않는다 */
	@Test
	void storedFailureCanBeRecheckedAfterTheSourceIsFixed() throws Exception {
		User u = newUser();
		String product = productWithFacts(u, "재검수");
		String id = json(postAs(u, "/api/products/{id}/pages", Map.of("kind", "BLOG"), product)).path("id").asString();
		// 다 만들어지지 않은 글은 다시 검수할 수 없다
		postAs(u, "/api/pages/{id}/check", Map.of(), id).andExpect(status().isConflict());
		drain();
		assertThat(json(getAs(u, "/api/pages/{id}", id)).path("report").path("passed").asBoolean()).isTrue();

		// 만든 뒤 금지 표현이 생기면 내보낼 때 걸리고, 그 실패가 저장된다
		setForbidden(product, "[\"보온\"]");
		getAs(u, "/api/pages/{id}/export?format=md", id).andExpect(status().isConflict());
		JsonNode stored = json(getAs(u, "/api/pages/{id}", id));
		assertThat(stored.path("report").path("passed").asBoolean()).isFalse();
		// 금지 표현을 지워도 저장된 실패 때문에 막혀 있다
		setForbidden(product, "[]");
		getAs(u, "/api/pages/{id}/export?format=md", id).andExpect(status().isConflict());

		int usageBefore = usage.list(new UserId(u.id()), null, null).size();
		int usedBefore = json(getAs(u, "/api/me/credits")).path("used").asInt();
		JsonNode rechecked = json(postAs(u, "/api/pages/{id}/check", Map.of(), id).andExpect(status().isOk()));
		assertThat(rechecked.path("id").asString()).isEqualTo(id);
		assertThat(rechecked.path("report").path("passed").asBoolean()).isTrue();
		// 글 내용은 그대로다
		assertThat(rechecked.path("sections").toString()).isEqualTo(stored.path("sections").toString());
		getAs(u, "/api/pages/{id}/export?format=md", id).andExpect(status().isOk());
		assertThat(usage.list(new UserId(u.id()), null, null)).hasSize(usageBefore);
		assertThat(json(getAs(u, "/api/me/credits")).path("used").asInt()).isEqualTo(usedBefore);

		// 남의 글은 404
		postAs(newUser(), "/api/pages/{id}/check", Map.of(), id).andExpect(status().isNotFound());
	}

	private void setForbidden(String product, String terms) {
		jdbc.sql("update brands set forbidden_terms = cast(:terms as jsonb) where id = (select brand_id from products where id = :p)")
				.param("terms", terms).param("p", UUID.fromString(product)).update();
	}

	private String productWithFacts(User u, String brand) throws Exception {
		String product = createProduct(u, brand);
		addFact(u, product, "보온 12시간", "자체 시험 결과");
		addFact(u, product, "무게 280g", "실측");
		addFact(u, product, "새지 않는 이중 잠금", null);
		return product;
	}

	private ResultActions patchAs(User user, String id, Map<String, Object> body) throws Exception {
		return call(user, patch("/api/pages/{id}/blocks", id).contentType(MediaType.APPLICATION_JSON)
				.content(mapper.writeValueAsString(new HashMap<>(body))));
	}

	/** @return 올린 사진의 번호 */
	private String uploadPhoto(User u, String product, Color color) throws Exception {
		return json(call(u, multipart("/api/products/{id}/photos", product)
				.file(new MockMultipartFile("file", "p.jpg", "image/jpeg", Samples.photo(color, Color.GRAY))).param("kind", "PRODUCT")).andExpect(status().isCreated()))
				.path("id").asString();
	}

	private static List<String> kinds(JsonNode page) {
		List<String> out = new ArrayList<>();
		page.path("sections").forEach(s -> out.add(s.path("kind").asString()));
		return out;
	}

	/** 대기열은 모든 테스트가 같이 쓰므로, 남은 작업까지 전부 처리한다 */
	private void drain() {
		while (worker.runOnce()) {
		}
	}
}
