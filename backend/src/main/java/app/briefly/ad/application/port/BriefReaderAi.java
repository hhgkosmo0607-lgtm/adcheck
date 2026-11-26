package app.briefly.ad.application.port;
import java.util.List;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.ad.domain.brief.BriefExtraction;
import app.briefly.ad.domain.context.AdContext;
/** 요청 문장을 브리프 항목으로 읽는다. 실패하면 되묻기용 빈 값. */
public interface BriefReaderAi {
	record Read(BriefExtraction value, List<LlmUsage> usages, boolean succeeded) {}
	Read extract(String rawText, AdContext ctx);
}
