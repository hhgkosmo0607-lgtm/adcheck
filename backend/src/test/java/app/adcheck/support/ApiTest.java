package app.adcheck.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 통합 테스트 도우미: 사용자별 로그인 토큰으로 API를 부른다. */
public abstract class ApiTest {

	public static final String SECRET = "test-secret-test-secret-test-secret-0123456789";

	@Autowired
	protected MockMvc mvc;

	@Autowired
	protected JsonMapper mapper;

	protected record User(UUID id, String token) {
	}

	protected User newUser() {
		UUID id = UUID.randomUUID();
		return new User(id, TestTokens.issue(SECRET, id, id + "@test.adcheck"));
	}

	protected ResultActions call(User user, AbstractMockHttpServletRequestBuilder<?> req) throws Exception {
		if (user != null) req.header("Authorization", "Bearer " + user.token());
		return mvc.perform(req);
	}

	protected ResultActions getAs(User user, String url, Object... vars) throws Exception {
		return call(user, get(url, vars));
	}

	protected ResultActions postAs(User user, String url, Object body, Object... vars) throws Exception {
		return call(user, post(url, vars).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)));
	}

	protected ResultActions putAs(User user, String url, Object body, Object... vars) throws Exception {
		return call(user, put(url, vars).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)));
	}

	protected JsonNode json(ResultActions r) throws Exception {
		return mapper.readTree(r.andReturn().getResponse().getContentAsString());
	}

	/** 브랜드 하나와 제품 하나를 만든다. @return 제품 ID */
	protected String createProduct(User user, String brandName) throws Exception {
		String brand = createBrand(user, brandName);
		return json(postAs(user, "/api/brands/{id}/products",
				java.util.Map.of("name", brandName + " 텀블러", "price", "29,000원", "salesUrl", "https://example.com/shop"),
				brand)).path("product").path("id").asString();
	}

	protected String createBrand(User user, String name) throws Exception {
		var body = java.util.Map.of("name", name, "target", "20대 직장인",
				"tone", java.util.Map.of("honorific", true, "emoji", false, "personality", "친근함"));
		return json(postAs(user, "/api/brands", body)).path("id").asString();
	}

	protected String addFact(User user, String productId, String content, String evidence) throws Exception {
		var body = new java.util.HashMap<String, String>();
		body.put("content", content);
		if (evidence != null) body.put("evidence", evidence);
		return json(postAs(user, "/api/products/{id}/facts", body, productId)).path("code").asString();
	}
}
