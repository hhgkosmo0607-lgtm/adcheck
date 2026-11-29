package app.adcheck.platform.ai;

import java.util.List;

import app.adcheck.shared.domain.ai.LlmUsage;

/** AI를 부르고 그 사용량 줄을 모으는 곳. 사용량을 목록으로 모으는 호출부가 쓴다. */
public final class AiUsages {

	private AiUsages() {
	}

	/**
	 * 한 번 부르고 사용량 줄을 sink에 더한다. 성공이면 예비로 넘기기 전에 실패한 시도들과 답을 준 호출,
	 * 실패면 실패한 시도들(라우터를 거치지 않았으면 이 호출 한 줄)을 더한 뒤 그 LlmException을 그대로 던진다.
	 */
	public static LlmResult call(LlmClient llm, LlmCall call, List<LlmUsage> sink) {
		LlmResult result;
		try {
			result = llm.completeRecorded(call);
		} catch (LlmException e) {
			sink.addAll(e.usages());
			throw e;
		}
		sink.addAll(result.usages());
		return result;
	}
}
