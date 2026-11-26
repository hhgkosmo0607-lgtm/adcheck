package app.briefly.dev;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import app.briefly.support.ApiTest;
import app.briefly.support.IntegrationTest;

/**
 * 화면(TypeScript) 타입의 원본. 자바 클래스 → OpenAPI → web/src/api/schema.d.ts
 * 실행: ./gradlew exportOpenApi  (그다음 web에서 npm run gen:api)
 */
@Tag("openapi")
@IntegrationTest
class OpenApiExportTest extends ApiTest {

	@Test
	void export() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		Path out = Path.of(System.getProperty("briefly.repoRoot", ".."), "web", "src", "api", "openapi.json");
		Files.createDirectories(out.getParent());
		Files.writeString(out, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(mapper.readTree(body)));
	}
}
