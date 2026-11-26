package app.briefly.ad.application.content;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.photo.PhotoPlan;
import app.briefly.ad.domain.photo.PhotoRules;
import app.briefly.shared.domain.UserId;

/** 카드에서 고를 수 있는 사진과 허용 카드 번호를 읽는다. */
public class PhotoChoices {
	private final ContentVersions versions;

	public PhotoChoices(ContentVersions versions) {
		this.versions = versions;
	}

	public List<PhotoChoice> photoChoices(UserId user, UUID contentId) {
		Content c = versions.find(user, contentId);
		PhotoPlan plan = c.photoPlan() == null ? PhotoPlan.none() : c.photoPlan();
		return choosable(versions.source(user, c).ctx()).stream().map(a -> new PhotoChoice(a,
				plan.cards().entrySet().stream().filter(e -> e.getValue().equals(a.id())).map(Map.Entry::getKey).sorted().toList(),
				plan.excluded().stream().filter(e -> a.id().equals(e.photoId())).map(PhotoPlan.Excluded::reason).findFirst()
						.orElse(null),
				plan.cards().keySet().stream().filter(card -> PhotoRules.replaceable(c.copy(), plan, card, a)).sorted().toList()))
				.toList();
	}

	public record PhotoChoice(AdPhoto asset, List<Integer> cards, String excludedReason, List<Integer> allowedCards) {
	}

	private static List<AdPhoto> choosable(AdContext ctx) {
		return ctx.photos();
	}
}
