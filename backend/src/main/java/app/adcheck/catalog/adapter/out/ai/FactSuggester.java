package app.adcheck.catalog.adapter.out.ai;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import app.adcheck.shared.domain.ai.LlmUsage;
import java.util.Locale;

import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.check.ComplianceRules;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.catalog.application.port.FactSuggesterAi;
import app.adcheck.catalog.application.port.PhotoReader.Photo;
import app.adcheck.platform.ai.AiUsages;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.ai.LlmImage;
import app.adcheck.platform.ai.LlmJson;

/**
 * 장점 찾기 (간편 모드). AI가 판매 페이지 글과 제품 사진에서 장점 후보를 내고, 사용자는 맞는 것만 고른다.
 * AI 답을 그대로 믿지 않는다: 페이지에서 왔다는 후보는 인용한 문장이 실제 페이지 글에 있어야 하고,
 * 질병 표현은 버리고, 최상급·효능 표현은 페이지 인용에 그 말이 있을 때만 남기되 근거 확인 경고를 단다.
 */
@Component
public class FactSuggester implements FactSuggesterAi {

	public static final int MAX_PHOTOS = 4;
	public static final int MAX_SUGGESTIONS = 8;
	static final int MAX_CONTENT = 50;
	static final int MAX_EVIDENCE = 200;

	private record Dto(List<Item> facts) {
	}

	private record Item(String content, String source, String quote) {
	}

	private final LlmClient llm;
	private final FactPrompts prompts;
	private final JsonMapper mapper;

	public FactSuggester(LlmClient llm, FactPrompts prompts, JsonMapper mapper) {
		this.llm = llm;
		this.prompts = prompts;
		this.mapper = mapper;
	}

	public Suggested suggest(AdContext ctx, String pageText, List<Photo> photos) {
		List<LlmImage> images = photos.stream().limit(MAX_PHOTOS)
				.map(p -> new LlmImage(p.bytes(), p.contentType())).toList();
		var usages = new ArrayList<LlmUsage>();
		try {
			var res = AiUsages.call(llm, prompts.facts(ctx, pageText, images), usages);
			Dto dto = LlmJson.parse(mapper, res.text(), Dto.class);
			return new Suggested(filter(dto.facts() == null ? List.of() : dto.facts(), ctx, pageText), List.copyOf(usages));
		} catch (LlmException e) {
			throw new Failed(e, usages);
		}
	}

	static List<Suggestion> filter(List<Item> items, AdContext ctx, String pageText) {
		String page = pageText == null ? null : squash(pageText);
		var seen = new HashSet<String>();
		ctx.facts().forEach(f -> seen.add(squash(f.content())));
		List<Suggestion> out = new ArrayList<>();
		for (Item i : items) {
			if (i == null || i.content() == null) continue;
			String content = i.content().strip();
			if (content.length() < 2 || content.length() > MAX_CONTENT || !seen.add(squash(content))) continue;
			if (!ComplianceRules.medicalTerms(content).isEmpty()) continue;
			Source source = "PAGE".equalsIgnoreCase(i.source()) ? Source.PAGE : Source.PHOTO;
			String quote = i.quote() == null ? "" : i.quote().strip();
			if (source == Source.PAGE) {
				// 인용이 실제 페이지 글에 있어야 한다 (띄어쓰기는 무시). 없으면 AI가 지어낸 것으로 본다
				if (page == null || quote.length() < 2 || !page.contains(squash(quote))) continue;
			}
			String quoteLower = quote.toLowerCase(Locale.ROOT);
			var claims = ComplianceRules.claimTerms(content);
			if (claims.stream().anyMatch(t -> source != Source.PAGE || !quoteLower.contains(t))) {
				continue;
			}
			String evidence = source == Source.PAGE ? "판매 페이지 표기: “" + quote + "”" : "제품 사진에서 확인";
			if (evidence.length() > MAX_EVIDENCE) evidence = evidence.substring(0, MAX_EVIDENCE - 2) + "…”";
			out.add(Suggestion.of(content, evidence, source, source == Source.PAGE ? quote : null, !claims.isEmpty()));
			if (out.size() >= MAX_SUGGESTIONS) break;
		}
		return out;
	}

	/** 비교용: 공백 빼고 소문자 */
	static String squash(String s) {
		return s.replaceAll("[\\s\\u00a0]+", "").toLowerCase(Locale.ROOT);
	}
}
