package app.adcheck.catalog.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.catalog.application.port.DocumentFactAi;
import app.adcheck.catalog.application.port.ImageTextAi;
import app.adcheck.catalog.domain.DocumentFacts;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmJson;
import app.adcheck.platform.ai.LlmSchema;
import app.adcheck.platform.image.ImageShrink;
import app.adcheck.shared.domain.ai.Stage;

/**
 * DocumentFactAi 구현. 쪽 묶음을 JSON으로 실어 보내고, 답(JSON)을 후보로 옮기기만 한다.
 * 후보를 믿을지는 여기서 정하지 않는다 (인용·숫자 검증은 domain의 DocumentFacts).
 * 이미지로 된 쪽(사진 파일, 스캔한 PDF 쪽)의 글자 옮겨 적기(ImageTextAi)도 맡는다: 글자가 보이는 크기(긴 변 1,600픽셀)로 줄여 보내고,
 * 사진이 붙은 사실 뽑기(FACTS)라 이미지를 받는 제공자로 간다.
 * 사용자 글 첫 줄의 "# 문서 작업: FACTS"(제품 하나)·"SORT"(브랜드에 한꺼번에)·"TRANSCRIBE"(이미지)는 어떤 호출인지 알리는 표시다 (가짜 AI도 이 줄을 본다).
 */
@Component
public class DocumentFactExtractor implements DocumentFactAi, ImageTextAi {

	static final String MARK = "# 문서 작업: FACTS";
	static final String SORT_MARK = "# 문서 작업: SORT";
	static final String TRANSCRIBE_MARK = "# 문서 작업: TRANSCRIBE";
	static final int IMAGE_SIDE = 1600;
	static final LlmSchema TEXT_SHAPE = new LlmSchema("image_text", LlmSchema.object(LlmSchema.fields("text", LlmSchema.string())));

	private record TextDto(String text) {
	}
	static final String PAGES_TITLE = "## 쪽 목록 (JSON)";

	/** 답의 모양 (지시문 "출력"의 JSON과 같다). 지시문의 출력 모양을 바꾸면 여기도 함께 고친다 */
	static final LlmSchema SHAPE = new LlmSchema("document_facts", LlmSchema.object(LlmSchema.fields(
			"facts", LlmSchema.array(LlmSchema.object(LlmSchema.fields(
					"statement", LlmSchema.string(), "quote", LlmSchema.string(), "locator", LlmSchema.string()))))));

	static final LlmSchema SORT_SHAPE = new LlmSchema("document_sort", LlmSchema.object(LlmSchema.fields(
			"facts", LlmSchema.array(LlmSchema.object(LlmSchema.fields(
					"product", LlmSchema.string(), "statement", LlmSchema.string(), "quote", LlmSchema.string(), "locator", LlmSchema.string()))))));

	private record Dto(List<Item> facts) {
	}

	private record Item(String product, String statement, String quote, String locator) {
	}

	private final LlmClient llm;
	private final JsonMapper mapper;
	private final Map<String, String> prompts = new ConcurrentHashMap<>();

	public DocumentFactExtractor(LlmClient llm, JsonMapper mapper) {
		this.llm = llm;
		this.mapper = mapper;
	}

	@Override
	public Extracted extract(String productName, String fileName, List<DocumentFacts.Page> pages) {
		var res = llm.completeRecorded(call(productName, fileName, pages));
		Dto dto = LlmJson.parse(mapper, res.text(), Dto.class);
		var proposals = (dto.facts() == null ? List.<Item>of() : dto.facts()).stream().filter(Objects::nonNull)
				.map(i -> new DocumentFacts.Proposal(i.statement(), i.quote(), i.locator())).toList();
		return new Extracted(proposals, res.usages());
	}

	@Override
	public Sorted sort(String brandName, List<String> products, String fileName, List<DocumentFacts.Page> pages) {
		var res = llm.completeRecorded(sortCall(brandName, products, fileName, pages));
		Dto dto = LlmJson.parse(mapper, res.text(), Dto.class);
		var placed = (dto.facts() == null ? List.<Item>of() : dto.facts()).stream().filter(Objects::nonNull)
				.map(i -> new Placed(i.product(), new DocumentFacts.Proposal(i.statement(), i.quote(), i.locator()))).toList();
		return new Sorted(placed, res.usages());
	}

	LlmCall sortCall(String brandName, List<String> products, String fileName, List<DocumentFacts.Page> pages) {
		String known = products.isEmpty() ? "(아직 없음)" : String.join("\n", products.stream().map(n -> "- " + n).toList());
		String user = SORT_MARK + "\n\n## 브랜드\n브랜드명: " + brandName + "\n파일: " + fileName + "\n\n## 이미 있는 제품\n" + known + "\n\n"
				+ PAGES_TITLE + "\n" + mapper.writeValueAsString(payload(pages)) + "\n";
		return new LlmCall(Stage.FACTS, prompt("sort"), user, true, 0.0).withSchema(SORT_SHAPE);
	}

	@Override
	public Read read(String fileName, String locator, byte[] image, String contentType) {
		var res = llm.completeRecorded(transcribeCall(fileName, locator, image, contentType));
		TextDto dto = LlmJson.parse(mapper, res.text(), TextDto.class);
		return new Read(dto.text() == null ? "" : dto.text(), res.usages());
	}

	LlmCall transcribeCall(String fileName, String locator, byte[] image, String contentType) {
		String user = TRANSCRIBE_MARK + "\n\n파일: " + fileName + "\n위치: " + locator + "\n";
		return new LlmCall(Stage.FACTS, prompt("transcribe"), user, true, 0.0, List.of(ImageShrink.shrink(image, contentType, IMAGE_SIDE)))
				.withSchema(TEXT_SHAPE);
	}

	LlmCall call(String productName, String fileName, List<DocumentFacts.Page> pages) {
		String user = MARK + "\n\n## 제품\n제품명: " + productName + "\n파일: " + fileName + "\n\n" + PAGES_TITLE + "\n"
				+ mapper.writeValueAsString(payload(pages)) + "\n";
		return new LlmCall(Stage.FACTS, prompt("facts"), user, true, 0.0).withSchema(SHAPE);
	}

	private static List<Map<String, String>> payload(List<DocumentFacts.Page> pages) {
		return pages.stream().map(p -> {
			var one = new LinkedHashMap<String, String>();
			one.put("locator", p.locator());
			one.put("text", p.text());
			return (Map<String, String>) one;
		}).toList();
	}

	private String prompt(String name) {
		return prompts.computeIfAbsent(name, n -> {
			try {
				return new ClassPathResource("prompts/document/" + n + ".md").getContentAsString(StandardCharsets.UTF_8);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		});
	}
}
