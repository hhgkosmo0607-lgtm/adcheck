package app.briefly.catalog.adapter.out.ai;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
import app.briefly.shared.domain.ProductSpecs.SpecLine;
import tools.jackson.databind.json.JsonMapper;
import app.briefly.catalog.application.port.SpecSuggesterAi;
import app.briefly.shared.domain.ai.Stage;
import app.briefly.support.ScriptedLlmClient;

/** 후기 찾기 단계·파싱 실패에서도 사용량을 보존한다. */
class SpecSuggesterTest {
    @Test void usesSpecsStageWithEitherPromptVersion() {
        for (var version : new String[]{"v1", "v2"}) {
            var llm = new ScriptedLlmClient().on(Stage.SPECS, "{\"lines\":[{\"label\":\"소재\",\"value\":\"면\"}]}");
            var reply = new SpecSuggester(llm, JsonMapper.builder().build(), new FactPrompts(version)).suggest("페이지 실제 후기");
            assertThat(reply.lines()).containsExactly(new SpecLine("소재", "면"));
            assertThat(reply.usages().getFirst().stage()).isEqualTo(Stage.SPECS);
            assertThat(llm.count(Stage.SPECS)).isEqualTo(1);
        }
    }
    @Test void invalidJsonRetainsReceivedUsage() {
        var llm = new ScriptedLlmClient().on(Stage.SPECS, "잘못된 JSON");
        try {
            new SpecSuggester(llm, JsonMapper.builder().build(), new FactPrompts()).suggest("페이지");
            fail("해석 실패여야 한다");
        } catch (SpecSuggesterAi.Failed e) { assertThat(e.usages()).hasSize(1); }
    }
}
