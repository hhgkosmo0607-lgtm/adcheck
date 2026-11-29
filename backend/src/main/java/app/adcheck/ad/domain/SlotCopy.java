package app.adcheck.ad.domain;

import java.util.List;

/**
 * 칸 하나의 카피.
 *
 * @param factIds          이 문장의 근거가 되는 사실 번호 (예: fact_03)
 * @param generalKnowledge 브랜드 사실이 아닌 일반 지식 문장. 미리보기에서 사용자가 확인해야 게시할 수 있다.
 */
public record SlotCopy(String name, String text, List<String> factIds, boolean generalKnowledge) {

	public SlotCopy {
		factIds = factIds == null ? List.of() : List.copyOf(factIds);
	}
}
