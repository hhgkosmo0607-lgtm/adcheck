package app.adcheck.flow;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import app.adcheck.ad.application.port.CardPainter;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.catalog.application.port.SalesPageReader;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.platform.job.JobWorker;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.ApiTest;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.IntegrationTest;

/** 판매 페이지를 자동으로 읽고 생성 카피에 참고 재료를 전달한다. 외부 연결은 쓰지 않는다. */
@IntegrationTest
@Import(AdMaterialsFlowTest.FakeAi.class)
class AdMaterialsFlowTest extends ApiTest {
    static class RecordingAi extends DemoLlmClient {
        final List<LlmCall> calls = new ArrayList<>();
        @Override public LlmResult complete(LlmCall call) {
            calls.add(call);
            return super.complete(call);
        }
    }
    @TestConfiguration static class FakeAi {
        @Bean @Primary RecordingAi materialLlm() { return new RecordingAi(); }
    }
    @MockitoBean SalesPageReader pages;
    @MockitoBean CardPainter renderer;
    @Autowired JobWorker worker;
    @Autowired RecordingAi llm;

    @Test void salesPageAutomaticallyReachesCopyInput() throws Exception {
        when(pages.read(any())).thenReturn(new SalesPageReader.Result("차분한 파란 색감", null));
        when(renderer.render(any())).thenAnswer(inv -> {
            RenderInput input = inv.getArgument(0);
            return input.copy().cards().stream().map(c -> new byte[]{1}).toList();
        });
        var user = newUser();
        String product = createProduct(user, "재료 시험");
        addFact(user, product, "보온 12시간", "자체 시험");
        addFact(user, product, "무게 280g", "실측");
        String request = json(postAs(user, "/api/requests", Map.of("productId", product, "goal", "PURCHASE",
                "template", "PRODUCT_INTRO", "keyFactId", "fact_01"))).path("id").asString();
        while (worker.runOnce()) { }
        assertThat(json(getAs(user, "/api/requests/{id}", request)).path("status").asString()).isEqualTo("DONE");
        assertThat(llm.calls.stream().filter(c -> c.stage() == Stage.FACTS)).hasSize(1);
        assertThat(llm.calls.stream().filter(c -> c.stage() == Stage.COPY)).anySatisfy(c ->
                assertThat(c.user()).contains("## 광고 재료 (참고)", "- [PAGE] 차분한 파란 색감", "factIds에는 넣지 않는다"));
        verify(pages, times(1)).read("https://example.com/shop");
    }
}
