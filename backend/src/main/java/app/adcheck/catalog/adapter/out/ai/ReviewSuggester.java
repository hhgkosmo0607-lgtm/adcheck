package app.adcheck.catalog.adapter.out.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import app.adcheck.catalog.application.port.ReviewSuggesterAi;
import app.adcheck.platform.ai.AiUsages;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmJson;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 후기 찾기 호출과 응답 해석. 원문 포함 여부는 유스케이스에서 검사한다. */
@Component
public class ReviewSuggester implements ReviewSuggesterAi {
    private final LlmClient llm;
    private final JsonMapper mapper;
    private final FactPrompts prompts;
    public ReviewSuggester(LlmClient llm, JsonMapper mapper, FactPrompts prompts) {
        this.llm = llm; this.mapper = mapper; this.prompts = prompts;
    }
    private record Dto(List<String> quotes) { }
    public Suggested suggest(String page) {
        var usages = new ArrayList<LlmUsage>();
        try {
            var reply = AiUsages.call(llm, prompts.reviews(page), usages);
            var dto = LlmJson.parse(mapper, reply.text(), Dto.class);
            return new Suggested(dto.quotes() == null ? List.of() : dto.quotes(), List.copyOf(usages));
        } catch (RuntimeException e) { throw new Failed(e, usages); }
    }
}
