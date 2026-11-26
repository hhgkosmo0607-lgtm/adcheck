package app.briefly.catalog.adapter.out.ai;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import app.briefly.ad.domain.context.AdContext;
import app.briefly.platform.ai.LlmCall;
import app.briefly.platform.ai.LlmImage;
import app.briefly.shared.domain.ai.Stage;

/** 카탈로그 AI 지시문(장점 후보·후기 찾기·사진 종류 붙이기)을 읽고 조립한다. */
@Component
public class FactPrompts {
	private final String version;

	public FactPrompts() { this("v2"); }

	@org.springframework.beans.factory.annotation.Autowired
	public FactPrompts(@org.springframework.beans.factory.annotation.Value("${briefly.prompts.version:v2}") String version) {
		if (!List.of("v1", "v2").contains(version)) throw new IllegalArgumentException("지시문 버전은 v1 또는 v2로 골라주세요");
		this.version = version;
	}
	private final Map<String, String> cache = new ConcurrentHashMap<>();
	public LlmCall facts(AdContext ctx, String pageText, List<LlmImage> images) {
		var u = new StringBuilder();
		section(u, "제품", productLines(ctx));
		section(u, "이미 등록된 장점", ctx.facts().isEmpty() ? "없음"
				: String.join("\n", ctx.facts().stream().map(f -> "- " + f.content()).toList()));
		section(u, "판매 페이지 글", pageText == null ? "없음 (사진만 보고 찾는다)" : pageText);
		section(u, "사진", images.isEmpty() ? "없음" : images.size() + "장 첨부");
		return new LlmCall(Stage.FACTS, system("facts"), u.toString(), true, 0.2, images);
	}

    public LlmCall specs(String page) {
        return new LlmCall(Stage.SPECS, system("specs"), page, true, 0.0);
    }

	public LlmCall reviews(String page) {
		return new LlmCall(Stage.REVIEWS, system("reviews"), page, true, 0.0);
	}

	/** 사진 종류 붙이기. v1(비교 기준)에는 이 단계가 없어 버전과 상관없이 v2 지시문을 쓴다 */
	public LlmCall photoKind(LlmImage image) {
		String system = cache.computeIfAbsent("v2/photo-kind", FactPrompts::read);
		return new LlmCall(Stage.PHOTO_KIND, system, "사진 1장 첨부. 종류와 주 피사체 위치를 JSON으로 답한다.", true, 0.0, List.of(image));
	}

	private static String productLines(AdContext ctx) {
		if (ctx.products().size() > 1) return "브랜드명: " + ctx.brand().name() + "\n" +
				String.join("\n", ctx.products().stream().map(p -> "제품명: " + p.name() + " / 가격: " + orNone(p.price())
						+ " / 판매처: " + (p.salesUrl() == null ? "없음" : "있음")).toList());
		var p = ctx.product();
		return """
				브랜드명: %s
				제품명: %s
				가격: %s
				판매처 링크: %s""".formatted(ctx.brand().name(), p == null ? "없음" : orNone(p.name()),
				p == null ? "없음" : orNone(p.price()),
				p == null || p.salesUrl() == null ? "없음" : "있음 (캡션에 프로필 링크 안내)");
	}

	private static void section(StringBuilder u, String title, String body) {
		u.append("## ").append(title).append('\n').append(body).append("\n\n");
	}

	private static String orNone(String v) {
		return v == null || v.isBlank() ? "없음" : v;
	}

	private String system(String stage) {
		return cache.computeIfAbsent(version + "/" + stage, FactPrompts::read);
	}

	private static String read(String file) {
		try {
			return new ClassPathResource("prompts/" + file + ".md").getContentAsString(StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
