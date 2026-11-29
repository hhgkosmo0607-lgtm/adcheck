package app.adcheck.catalog.adapter.out.ai;

import java.util.ArrayList;
import java.util.List;
import app.adcheck.shared.domain.ProductSpecs.SpecLine;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import app.adcheck.catalog.application.port.SpecSuggesterAi;
import app.adcheck.platform.ai.AiUsages;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmJson;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 상세 정보 호출과 응답 해석. 원문 검사는 유스케이스에서 한다. */
@Component
public class SpecSuggester implements SpecSuggesterAi {
    private final LlmClient llm;
    private final JsonMapper mapper;
    private final FactPrompts prompts;
    public SpecSuggester(LlmClient llm, JsonMapper mapper, FactPrompts prompts) {
        this.llm = llm; this.mapper = mapper; this.prompts = prompts;
    }
    private record Dto(List<SpecLine> lines) { }
    public Suggested suggest(String page) {
        var usages = new ArrayList<LlmUsage>();
        try {
            var reply = AiUsages.call(llm, prompts.specs(page), usages);
            var dto = LlmJson.parse(mapper, reply.text(), Dto.class);
            return new Suggested(dto.lines() == null ? List.of() : dto.lines(), List.copyOf(usages));
        } catch (RuntimeException e) { throw new Failed(e, usages); }
    }
}
