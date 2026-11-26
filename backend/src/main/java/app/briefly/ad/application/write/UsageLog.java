package app.briefly.ad.application.write;

import app.briefly.ad.application.port.AiFailure;
import app.briefly.ad.application.port.AiReply;

import java.util.ArrayList;
import java.util.List;

import app.briefly.shared.domain.ai.LlmUsage;

/** AI 호출의 사용량을 호출 순서대로 모은다. */
final class UsageLog {

	private final List<LlmUsage> usages = new ArrayList<>();

	List<LlmUsage> list() {
		return usages;
	}

	/** 답을 읽지 못한 호출도 사용량에 남긴다. */
	<T> T receive(java.util.function.Supplier<AiReply<T>> action) {
		try {
			var reply = action.get();
			usages.addAll(reply.usages());
			return reply.value();
		} catch (AiFailure e) {
			usages.addAll(e.usages());
			throw e.withUsages(usages);
		}
	}
}
