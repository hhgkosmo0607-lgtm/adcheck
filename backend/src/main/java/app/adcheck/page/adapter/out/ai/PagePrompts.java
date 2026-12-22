package app.adcheck.page.adapter.out.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.page.application.BlogPhotos;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.Section;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmSchema;
import app.adcheck.shared.domain.ai.Stage;

/**
 * 글 쓰기·고치기·의미 검수의 지시문(resources/prompts/page)을 읽고, 제품·사실·글을 사용자 글로 조립한다.
 * 사용자 글 첫 줄의 "# 페이지 작업: …"은 어떤 호출인지 알리는 표시다 (가짜 AI도 이 줄을 본다).
 */
@Component
public class PagePrompts {

	static final String MARK = "# 페이지 작업: ";

	/*
	 * 답의 모양 (지시문 "출력"의 JSON과 같다). 구조화 출력을 지원하는 제공자는 이 모양대로만 답한다.
	 * 지시문의 출력 모양을 바꾸면 여기도 함께 고친다.
	 */
	private static final Map<String, Object> FACT_IDS = LlmSchema.array(LlmSchema.string());
	private static final LlmSchema BLOG_SHAPE = writeShape(true);
	private static final LlmSchema DETAIL_SHAPE = writeShape(false);

	private static LlmSchema writeShape(boolean blog) {
		var section = LlmSchema.fields("kind", LlmSchema.string(), "heading", LlmSchema.string());
		if (blog) section.put("sceneQuery", LlmSchema.string());
		section.put("blocks", LlmSchema.array(LlmSchema.object(LlmSchema.fields(
				"type", LlmSchema.string(), "text", LlmSchema.string(), "factIds", FACT_IDS))));
		return new LlmSchema("page_write", LlmSchema.object(LlmSchema.fields(
				"plan", LlmSchema.object(LlmSchema.fields("target", LlmSchema.string(), "message", LlmSchema.string(), "factIds", FACT_IDS)),
				"title", LlmSchema.string(), "sections", LlmSchema.array(LlmSchema.object(section)))));
	}

	static final LlmSchema REPAIR_SHAPE = new LlmSchema("page_repair", LlmSchema.object(LlmSchema.fields(
			"blocks", LlmSchema.array(LlmSchema.object(LlmSchema.fields("sectionIndex", LlmSchema.integer(),
					"blockIndex", LlmSchema.integer(), "text", LlmSchema.string(), "factIds", FACT_IDS))))));
	static final LlmSchema REVIEW_SHAPE = new LlmSchema("page_review", LlmSchema.object(LlmSchema.fields(
			"findings", LlmSchema.array(LlmSchema.object(LlmSchema.fields(
					"sentence", LlmSchema.string(), "problem", LlmSchema.string(), "factId", LlmSchema.string()))))));

	private final Map<String, String> cache = new ConcurrentHashMap<>();

	public LlmCall write(PageKind kind, ProductSheet ctx, PageOptions options) {
		var u = new StringBuilder(MARK).append("WRITE_").append(kind.name()).append("\n\n");
		materials(u, ctx, options, !kind.rendered());
		section(u, "만들 것", kind.label());
		if (kind.rendered()) {
			var layout = options.layout();
			section(u, "업종", layout.label() + "\n쓸 수 있는 구역 (이 순서로 놓인다): " + layout.layoutNames());
		} else {
			section(u, "장면 검색어 선택지", String.join(", ", BlogPhotos.SCENES));
		}
		return new LlmCall(Stage.COPY, system(kind.rendered() ? "detail" : "blog"), u.toString(), true, 0.6)
				.withSchema(kind.rendered() ? DETAIL_SHAPE : BLOG_SHAPE);
	}

	public LlmCall repair(ProductSheet ctx, PageDraft draft, List<Finding> failed) {
		var u = new StringBuilder(MARK).append("REPAIR\n\n");
		materials(u, ctx, null, false);
		section(u, "글 전체", outline(draft));
		var lines = new StringBuilder();
		for (Finding f : failed) {
			draft.block(f.sectionIndex(), f.blockIndex()).ifPresent(block -> lines.append("- [").append(f.sectionIndex()).append(',')
					.append(f.blockIndex()).append("] ").append(oneLine(block.text())).append(" → 걸린 이유: ").append(f.message()).append('\n'));
		}
		section(u, "고칠 블록 ([sectionIndex,blockIndex] 글 → 걸린 이유)", lines.toString().strip());
		return new LlmCall(Stage.COPY, system("repair"), u.toString(), true, 0.3).withSchema(REPAIR_SHAPE);
	}

	public LlmCall review(ProductSheet ctx, PageDraft draft) {
		var u = new StringBuilder(MARK).append("REVIEW\n\n");
		section(u, "사실 목록", facts(ctx));
		section(u, "글", outline(draft));
		return new LlmCall(Stage.REVIEW, system("review"), u.toString(), true, 0.0).withSchema(REVIEW_SHAPE);
	}

	private static void materials(StringBuilder u, ProductSheet ctx, PageOptions options, boolean priceAllowed) {
		var brand = ctx.brand();
		var product = ctx.product();
		var lines = new StringBuilder("브랜드명: ").append(brand.name()).append("\n제품명: ").append(product.name());
		String price = product.displayPrice();
		if (options != null) lines.append("\n가격: ").append(price == null || price.isBlank() ? "없음"
				: price + (priceAllowed && options.includePrice() ? " (글에 꼭 한 번, 적힌 그대로 쓴다)" : " (글에 넣지 않는다)"));
		if (product.target() != null && !product.target().isBlank()) lines.append("\n타깃: ").append(product.target());
		var tone = brand.tone();
		if (tone != null) lines.append("\n말투: ").append(tone.honorific() ? "존댓말(해요체)" : "반말").append(tone.emoji() ? ", 이모지 조금" : ", 이모지 없이")
				.append(tone.personality() == null || tone.personality().isBlank() ? "" : ", " + tone.personality());
		section(u, "제품", lines.toString());
		section(u, "사실 목록", facts(ctx));
		if (product.specs().hasLines()) section(u, "상세 정보 (서버가 표로 따로 넣는다. 글에 다시 늘어놓지 않는다)",
				String.join("\n", product.specs().lines().stream().map(l -> "- " + l.label() + ": " + l.value()).toList()));
		if (options != null && options.mustInclude() != null) section(u, "꼭 넣을 내용", options.mustInclude());
		if (options != null && options.tone() != null) section(u, "말투 메모", options.tone());
		if (options != null && !options.notices().isEmpty()) section(u, "필수 고지 (서버가 글 끝에 따로 붙인다. 글에 쓰지 않는다)",
				String.join("\n", options.notices().stream().map(n -> "- " + n).toList()));
		if (brand.forbiddenTerms() != null && !brand.forbiddenTerms().isEmpty()) section(u, "쓰지 않을 표현", String.join(", ", brand.forbiddenTerms()));
	}

	/** 사실 한 줄: "- fact_01: 내용 (근거: …)" 또는 "(근거 없음)" */
	private static String facts(ProductSheet ctx) {
		return String.join("\n", ctx.facts().stream().map(f -> "- " + f.code() + ": " + oneLine(f.content())
				+ (f.hasEvidence() ? " (근거: " + oneLine(f.evidence()) + ")" : " (근거 없음)")).toList());
	}

	/** 글 전체를 자리 번호와 함께: "[구역,블록] 글 {사실 번호}" */
	private static String outline(PageDraft draft) {
		var out = new StringBuilder("제목: ").append(draft.title()).append('\n');
		for (int s = 0; s < draft.sections().size(); s++) {
			Section section = draft.sections().get(s);
			out.append("\n(").append(section.kind().name()).append(") ").append(section.heading() == null ? "" : section.heading()).append('\n');
			for (int b = 0; b < section.blocks().size(); b++) {
				Block block = section.blocks().get(b);
				out.append('[').append(s).append(',').append(b).append("] ").append(oneLine(block.text()));
				if (!block.factIds().isEmpty()) out.append(" {").append(String.join(", ", block.factIds())).append('}');
				out.append('\n');
			}
		}
		return out.toString().strip();
	}

	private static String oneLine(String text) {
		return text == null ? "" : text.replaceAll("\\s+", " ").strip();
	}

	private static void section(StringBuilder u, String title, String body) {
		u.append("## ").append(title).append('\n').append(body).append("\n\n");
	}

	private String system(String name) {
		return cache.computeIfAbsent(name, PagePrompts::read);
	}

	private static String read(String name) {
		try {
			return new ClassPathResource("prompts/page/" + name + ".md").getContentAsString(StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
