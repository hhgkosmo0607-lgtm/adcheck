package app.adcheck.ad.adapter.out.ai;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.ad.application.port.BriefReaderAi;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.brief.BriefExtraction;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.platform.ai.AiUsages;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.ai.LlmJson;
import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * 요청 문장 → 브리프 값 추출. 즉시 응답해야 하므로 작업 대기열을 거치지 않고 API 서버에서 바로 부른다.
 * AI가 실패해도 제작을 막지 않는다: 아무것도 추론하지 못한 것으로 보고 전부 버튼으로 묻는다.
 */
public class BriefNormalizer implements BriefReaderAi {

	private static final Logger log = LoggerFactory.getLogger(BriefNormalizer.class);

	private final LlmClient llm;
	private final PromptAssembler prompts;
	private final JsonMapper mapper;

	public BriefNormalizer(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		this.llm = llm;
		this.prompts = prompts;
		this.mapper = mapper;
	}

	private record Dto(String goal, String template, String keyFactCode, List<String> notes) {
	}

	public Read extract(String rawText, AdContext ctx) {
		var usages = new ArrayList<LlmUsage>();
		try {
			var res = AiUsages.call(llm, prompts.brief(rawText, ctx), usages);
			Dto dto = LlmJson.parse(mapper, res.text(), Dto.class);
			return new Read(new BriefExtraction(
					parseEnum(Goal.class, dto.goal()),
					parseEnum(TemplateType.class, dto.template()),
					dto.keyFactCode() != null && ctx.fact(dto.keyFactCode()).isPresent() ? dto.keyFactCode() : null,
					dto.notes() == null ? List.of() : dto.notes()), List.copyOf(usages), true);
		} catch (LlmException e) {
			log.warn("브리프 추출 실패, 전부 되묻기로 진행: {}", e.getMessage());
			return new Read(BriefExtraction.none(), List.copyOf(usages), false);
		}
	}

	private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
		if (value == null || value.isBlank() || "null".equals(value)) return null;
		try {
			return Enum.valueOf(type, value.strip());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
