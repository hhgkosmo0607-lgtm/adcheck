package app.briefly.catalog.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.catalog.application.port.DocumentFactAi;
import app.briefly.catalog.domain.DocumentFacts;
import app.briefly.platform.ai.LlmCall;
import app.briefly.platform.ai.LlmClient;
import app.briefly.platform.ai.LlmJson;
import app.briefly.platform.ai.LlmSchema;
import app.briefly.shared.domain.ai.Stage;

/**
 * DocumentFactAi 구현. 쪽 묶음을 JSON으로 실어 보내고, 답(JSON)을 후보로 옮기기만 한다.
 * 후보를 믿을지는 여기서 정하지 않는다 (인용·숫자 검증은 domain의 DocumentFacts).
 * 사용자 글 첫 줄의 "# 문서 작업: FACTS"는 어떤 호출인지 알리는 표시다 (가짜 AI도 이 줄을 본다).
 */
@Component
public class DocumentFactExtractor implements DocumentFactAi {

	static final String MARK = "# 문서 작업: FACTS";
	static final String PAGES_TITLE = "## 쪽 목록 (JSON)";

	/** 답의 모양 (지시문 "출력"의 JSON과 같다). 지시문의 출력 모양을 바꾸면 여기도 함께 고친다 */
	static final LlmSchema SHAPE = new LlmSchema("document_facts", LlmSchema.object(LlmSchema.fields(
			"facts", LlmSchema.array(LlmSchema.object(LlmSchema.fields(
					"statement", LlmSchema.string(), "quote", LlmSchema.string(), "locator", LlmSchema.string()))))));

	private record Dto(List<Item> facts) {
	}

	private record Item(String statement, String quote, String locator) {
	}

	private final LlmClient llm;
	private final JsonMapper mapper;
	private volatile String system;

	public DocumentFactExtractor(LlmClient llm, JsonMapper mapper) {
		this.llm = llm;
		this.mapper = mapper;
	}

	@Override
	public Extracted extract(String productName, String fileName, List<DocumentFacts.Page> pages) {
		var res = llm.complete(call(productName, fileName, pages));
		Dto dto = LlmJson.parse(mapper, res.text(), Dto.class);
		var proposals = (dto.facts() == null ? List.<Item>of() : dto.facts()).stream().filter(Objects::nonNull)
				.map(i -> new DocumentFacts.Proposal(i.statement(), i.quote(), i.locator())).toList();
		return new Extracted(proposals, res.usage());
	}

	LlmCall call(String productName, String fileName, List<DocumentFacts.Page> pages) {
		var payload = pages.stream().map(p -> {
			var one = new LinkedHashMap<String, String>();
			one.put("locator", p.locator());
			one.put("text", p.text());
			return (Map<String, String>) one;
		}).toList();
		String user = MARK + "\n\n## 제품\n제품명: " + productName + "\n파일: " + fileName + "\n\n" + PAGES_TITLE + "\n"
				+ mapper.writeValueAsString(payload) + "\n";
		return new LlmCall(Stage.FACTS, system(), user, true, 0.0).withSchema(SHAPE);
	}

	private String system() {
		String text = system;
		if (text == null) {
			try {
				text = new ClassPathResource("prompts/document/facts.md").getContentAsString(StandardCharsets.UTF_8);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
			system = text;
		}
		return text;
	}
}
