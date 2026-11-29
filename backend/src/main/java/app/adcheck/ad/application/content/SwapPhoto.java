package app.adcheck.ad.application.content;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.photo.PhotoRules;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;

/** 카드의 제품에 맞는 사진으로 바꾼다. */
public class SwapPhoto {
	private final ContentVersions versions;
	private final ContentStore contents;

	public SwapPhoto(ContentVersions versions, ContentStore contents) {
		this.versions = versions;
		this.contents = contents;
	}

	public Saved changePhoto(UserId user, UUID contentId, int card, UUID photoId) {
		Content prev = versions.find(user, contentId);
		ContentVersions.Source src = versions.source(user, prev);
		if (card < 1 || card > prev.copy().cards().size()) throw new BadRequestException("없는 카드: " + card);
		PhotoPlan plan = prev.photoPlan() == null ? PhotoPlan.none() : prev.photoPlan();
		UUID current = plan.cards().get(card);
		if (current == null) throw new BadRequestException(card + "번 카드에는 사진이 없어 바꿀 수 없습니다");
		if (choosable(src.ctx()).stream().noneMatch(a -> a.id().equals(photoId))) {
			throw new BadRequestException("이 제품의 사진이 아닙니다");
		}
		AdPhoto chosen = src.ctx().assets().stream().filter(a -> a.id().equals(photoId)).findFirst().orElseThrow();
		if (!PhotoRules.matchesSubject(prev.copy(), card, chosen))
			throw new BadRequestException("이 카드에서 소개하는 제품의 사진을 골라주세요");
		if (!PhotoRules.replaceable(prev.copy(), plan, card, chosen))
			throw new BadRequestException("이 카드에는 다른 카드에서 쓰지 않은 사진을 골라주세요. 생활 장면은 사용 장면 사진만 쓸 수 있어요");
		if (current.equals(photoId)) throw new BadRequestException("이미 이 사진입니다");
		Map<Integer, UUID> cards = new HashMap<>(plan.cards());
		cards.put(card, photoId);
		// AI가 뺀 사진이라도 사용자가 고르면 쓴다 (뺀 사진 목록에서 지운다)
		var excluded = plan.excluded().stream().filter(e -> !cards.containsValue(e.photoId())).toList();
		// 문장이 그대로라 검수 결과도 그대로 이어받는다
		return versions.save(user, prev, src, prev.copy(), contents.reviews(user, prev.id()), List.of(), Content.Origin.PHOTO,
				card + "번 카드 사진 바꿈", new PhotoPlan(cards, excluded, plan.byAi(), plan.usage()));
	}

	private static List<AdPhoto> choosable(AdContext ctx) {
		return ctx.photos();
	}
}
