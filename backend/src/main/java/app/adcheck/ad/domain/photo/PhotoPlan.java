package app.adcheck.ad.domain.photo;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.shared.domain.ai.LlmUsage;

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

	/** 이 카드의 사진을 asset으로 바꿀 수 있는지. 제품 소속을 지키고, 혼합형은 장면 종류와 한 번만 쓰기 규칙도 지킨다. */
	public boolean replaceable(CopyResult copy, int card, AdPhoto asset) {
		if (!copy.matchesSubject(card, asset)) return false;
		if (!copy.template().requiresRolePhotos()) return true;
		if (cards.entrySet().stream().anyMatch(e -> e.getKey() != card && e.getValue().equals(asset.id()))) return false;
		var role = copy.cards().get(card - 1).role();
		return !role.scenePhotoOnly() || asset.kind() == AdPhoto.Kind.SCENE;
	}
}
