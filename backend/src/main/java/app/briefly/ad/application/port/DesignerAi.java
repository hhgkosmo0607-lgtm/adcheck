package app.briefly.ad.application.port;
import java.util.List;
import java.util.Map;
import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.render.CardDesign;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.shared.domain.ai.LlmUsage;
/** 카드 디자인과 걸린 카드 고치기. 읽지 못한 답은 null. */
public interface DesignerAi {
	CardDesign design(Brief brief, AdContext ctx, RenderInput in, List<LlmUsage> usages);
	CardDesign fix(Brief brief, AdContext ctx, RenderInput in, CardDesign previous,
			Map<Integer, List<String>> problems, List<LlmUsage> usages);
}
