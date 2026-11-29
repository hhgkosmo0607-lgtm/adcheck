package app.adcheck.ad.application.photo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.ad.application.port.PhotoPickerAi;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.photo.PhotoSelection;
import app.adcheck.shared.domain.PhotoUse;
import app.adcheck.shared.domain.ai.LlmUsage;
/** 사진 고르기 흐름. 표지는 맨 앞 사진, 나머지 카드는 AI가 고르고, AI 실패 시 종류 규칙으로 계속한다. */
public class PhotoPlanner {
	public static final int MAX_PHOTOS = 15;
	private static final Logger log = LoggerFactory.getLogger(PhotoPlanner.class);
	private final PhotoPickerAi ai;
	public PhotoPlanner(PhotoPickerAi ai) { this.ai = ai; }
	public record Photo(AdPhoto asset, byte[] bytes) {}
	private static List<AdPhoto> assets(List<Photo> photos) { return photos.stream().map(Photo::asset).toList(); }
	/** 광고 옵션의 사진 쓰는 방식에 따라. ALL이면 AI가 고른 뒤 남은 사진까지 빈 카드에 채운다 */
	public PhotoPlan plan(CopyResult copy, List<Photo> photos, PhotoUse use) {
		return plan(copy, photos, use, null);
	}

	public PhotoPlan plan(CopyResult copy, List<Photo> photos, PhotoUse use, CreativeChoice choice) {
		return plan(copy, photos, use, choice, new ArrayList<>());
	}

	/** @param usages AI 사진 고르기의 사용량 줄을 더할 곳. 고르기가 실패해 종류대로 넣어도 실패한 시도의 줄이 남는다 */
	public PhotoPlan plan(CopyResult copy, List<Photo> photos, PhotoUse use, CreativeChoice choice, List<LlmUsage> usages) {
		if (!copy.template().aiPicksPhotos()) return new PhotoSelection(copy, assets(photos)).inOrder();
		PhotoPlan plan = plan(copy, photos, choice, usages);
		// 혼합형은 한 사진을 한 번만 쓰므로 남은 사진을 더 채우지 않는다
		return use == PhotoUse.ALL && !copy.template().requiresRolePhotos() ? new PhotoSelection(copy, assets(photos)).useAll(plan, choice) : plan;
	}

	public PhotoPlan plan(CopyResult copy, List<Photo> photos) {
		return plan(copy, photos, (CreativeChoice) null, new ArrayList<>());
	}

	/** AI가 고르고, 표지는 맨 앞 사진으로 고정한 뒤 틀의 규칙(혼합형: 한 번만·장면 카드는 장면 사진)으로 고친다 */
	private PhotoPlan plan(CopyResult copy, List<Photo> photos, CreativeChoice choice, List<LlmUsage> usages) {
		if (!copy.template().aiPicksPhotos()) return new PhotoSelection(copy, assets(photos)).inOrder();
		if (photos.isEmpty()) return PhotoPlan.none();
		var all = new PhotoSelection(copy, assets(photos));
		return all.fitMixed(all.withCover(pick(copy, photos, choice, usages), choice));
	}

	private PhotoPlan pick(CopyResult copy, List<Photo> photos, CreativeChoice choice, List<LlmUsage> usages) {
		List<Photo> sent = photos.subList(0, Math.min(MAX_PHOTOS, photos.size()));
		try {
			PhotoPlan plan = ai.pick(copy, sent, choice, usages);
			if (plan != null) {
				if (copy.subject() == null) return plan;
				if (copy.subject().grouped()) return new PhotoSelection(copy, assets(photos)).balance(plan, choice);
				var cards = new LinkedHashMap<>(plan.cards());
				var rejected = plan.excluded().stream().map(PhotoPlan.Excluded::photoId).collect(Collectors.toSet());
				new PhotoSelection(copy, assets(photos.stream().filter(p -> !rejected.contains(p.asset().id())).toList())).byKind(choice).cards().forEach(cards::putIfAbsent);
				return new PhotoPlan(cards, plan.excluded(), plan.byAi(), plan.usage());
			}
			log.warn("사진 고르기: AI 답을 쓸 수 없어 사진 종류대로 넣습니다");
		} catch (RuntimeException e) {
			log.warn("사진 고르기 실패, 사진 종류대로 넣습니다: {}", e.getMessage());
		}
		var fallback = new PhotoSelection(copy, assets(photos));
		return copy.template().requiresRolePhotos() ? fallback.forMixed() : fallback.byKind(choice);
	}

}
