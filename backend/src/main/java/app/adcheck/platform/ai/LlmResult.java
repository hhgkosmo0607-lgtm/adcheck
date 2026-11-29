package app.adcheck.platform.ai;

import java.util.ArrayList;
import java.util.List;

import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * AI 답과 사용량.
 *
 * @param failed 이 답을 받기 전에 실패한 시도들의 사용량 줄 (라우터가 예비로 넘긴 경우). 대개 빈 목록
 */
public record LlmResult(String text, LlmUsage usage, List<LlmUsage> failed) {

	public LlmResult {
		failed = failed == null ? List.of() : List.copyOf(failed);
	}

	public LlmResult(String text, LlmUsage usage) {
		this(text, usage, List.of());
	}

	/** 기록할 사용량 줄 전부: 실패한 시도들 다음에 답을 준 호출 */
	public List<LlmUsage> usages() {
		var out = new ArrayList<LlmUsage>(failed);
		if (usage != null) out.add(usage);
		return List.copyOf(out);
	}
}
