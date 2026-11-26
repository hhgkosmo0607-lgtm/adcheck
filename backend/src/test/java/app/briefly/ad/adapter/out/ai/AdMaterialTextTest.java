package app.briefly.ad.adapter.out.ai;

import static org.assertj.core.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.context.AdMaterial;
import app.briefly.support.Samples;

/** 기획·일반 카피·혼합형·사진만 캡션에 같은 참고 칸을 전달한다. */
class AdMaterialTextTest {
    @Test void commonMaterialsReachAllWritingTemplates() {
        var ctx = Samples.ctx().withMaterials(List.of(new AdMaterial("파란 색감", AdMaterial.Source.PHOTO, null)));
        var prompts = new PromptAssembler();
        for (var template : TemplateType.values()) {
            var brief = Samples.brief(template);
            assertThat(prompts.copy(brief, ctx, "{}", List.of()).user()).contains(
                    "## 광고 재료 (참고)", "- [PHOTO] 파란 색감", "factIds에는 넣지 않는다");
            assertThat(prompts.plan(brief, ctx).user()).contains("## 광고 재료 (참고)");
        }
        assertThat(AdContextText.factLines(ctx.facts())).doesNotContain("파란 색감");
    }

    @Test void emptyMaterialsKeepOriginalInput() {
        var text = new StringBuilder();
        AdContextText.materials(text, Samples.ctx());
        assertThat(text).isEmpty();
    }
}
