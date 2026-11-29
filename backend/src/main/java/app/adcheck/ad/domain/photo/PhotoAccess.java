package app.adcheck.ad.domain.photo;

import java.util.Set;

import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.context.AdPhoto;

/** 사진의 제품 소속·교체·배경 사용 가능 여부를 판단한다. */
final class PhotoAccess {
	private PhotoAccess() {}

	/** 제품 카드 배경은 같은 제품의 카드 사진만 쓴다. 공통 카드와 한 제품 광고는 기존 대표 사진을 쓴다. */
	public static Integer backdropCard(CopyResult copy, int card, Set<Integer> photoCards) {
		var subject = copy.subject();
		int owner = subject == null || !subject.grouped() ? -1 : subject.productIndex(card, copy.cards().size());
		// Integer.valueOf: 그냥 1이면 삼항식이 int가 되어 사진이 없을 때 null을 풀다가 멈춘다
		if (owner < 0) return photoCards.contains(1) ? Integer.valueOf(1) : photoCards.stream().findFirst().orElse(null);
		if (photoCards.contains(card)) return card;
		return photoCards.stream().filter(c -> subject.productIndex(c, copy.cards().size()) == owner)
				.sorted().findFirst().orElse(null);
	}

    /** 혼합형의 사진 교체도 장면 종류와 한 번만 쓰기 규칙을 지킨다. */
    public static boolean replaceable(CopyResult copy, PhotoPlan plan, int card, AdPhoto asset) {
        if (!matchesSubject(copy, card, asset)) return false;
        if (!copy.template().requiresRolePhotos()) return true;
        if (plan.cards().entrySet().stream().anyMatch(e -> e.getKey() != card && e.getValue().equals(asset.id()))) return false;
        var role = copy.cards().get(card - 1).role();
        return !role.scenePhotoOnly() || asset.kind() == AdPhoto.Kind.SCENE;
    }

	/** 제품 카드에는 그 제품의 사진만 들어간다. 표지와 끝 카드는 공통이다. */
	public static boolean matchesSubject(CopyResult copy, int card, AdPhoto asset) {
		var subject = copy.subject();
		if (subject == null) return true;
		int owner = subject.productIndex(card, copy.cards().size());
		return owner < 0 || subject.productIds().get(owner).equals(asset.productId());
	}

}
