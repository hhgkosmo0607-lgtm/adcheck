package app.briefly.ad.domain.photo;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.briefly.shared.domain.ai.LlmUsage;

/**
 * 카드마다 넣을 사진. 사진을 넣을 수 있는 카드 중 어울리는 사진이 없는 카드는 비운다.
 *
 * @param cards    카드 번호(1부터) → 사진(asset) ID
 * @param excluded AI가 광고에 쓰지 않기로 한 사진과 이유 (화면에 보여준다)
 * @param byAi     AI가 사진을 보고 골랐는지 (false면 사진 종류 표시대로 넣음)
 * @param usage    AI 호출 사용량 (없으면 null)
 */
public record PhotoPlan(Map<Integer, UUID> cards, List<Excluded> excluded, boolean byAi, LlmUsage usage) {

	public record Excluded(UUID photoId, String name, String reason) {
	}

	public PhotoPlan {
		cards = cards == null ? Map.of() : Map.copyOf(cards);
		excluded = excluded == null ? List.of() : List.copyOf(excluded);
	}

	public static PhotoPlan none() {
		return new PhotoPlan(Map.of(), List.of(), false, null);
	}
}
