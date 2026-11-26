package app.briefly.ad.application.port;

import java.util.List;
import app.briefly.shared.domain.ai.LlmUsage;

/** AI가 해석한 값과 이 호출에서 쓴 사용량. */
public record AiReply<T>(T value, List<LlmUsage> usages) {
	public AiReply { usages = List.copyOf(usages); }
}
