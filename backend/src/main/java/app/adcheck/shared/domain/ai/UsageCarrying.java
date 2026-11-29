package app.adcheck.shared.domain.ai;

import java.util.List;

/**
 * 사용량 줄을 지닌 실패. AI 호출이 실패해도 요금이 나갔을 수 있으므로 (거절·잘림, 예비로 넘기기 전의 시도),
 * 실패를 기록하는 쪽은 이 줄들도 함께 남긴다.
 */
public interface UsageCarrying {

	List<LlmUsage> usages();

	/** 예외와 그 원인들 가운데 처음 만나는 사용량 줄. 없으면 빈 목록 */
	static List<LlmUsage> of(Throwable e) {
		for (Throwable t = e; t != null; t = t.getCause()) {
			if (t instanceof UsageCarrying c) return c.usages();
			if (t.getCause() == t) break;
		}
		return List.of();
	}
}
