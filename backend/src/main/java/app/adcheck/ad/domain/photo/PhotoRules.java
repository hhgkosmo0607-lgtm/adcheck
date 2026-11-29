package app.adcheck.ad.domain.photo;

import java.util.List;
import java.util.Set;

import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.look.CreativeChoice;

/** 사진 선택·보정·사용 범위 규칙의 공용 입구. */
public final class PhotoRules {
	private PhotoRules() {}

	public static PhotoPlan inOrder(CopyResult copy, List<AdPhoto> photos) {
		return PhotoSelection.inOrder(copy, photos);
	}

	public static PhotoPlan forMixed(CopyResult copy, List<AdPhoto> photos) {
		return PhotoSelection.forMixed(copy, photos);
	}

	public static PhotoPlan withCover(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		return PhotoAdjustment.withCover(plan, copy, photos, choice);
	}

	public static boolean fixesCover(CopyResult copy, CreativeChoice choice) {
		return PhotoSelection.fixesCover(copy, choice);
	}

	public static PhotoPlan fitMixed(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos) {
		return PhotoAdjustment.fitMixed(plan, copy, photos);
	}

	public static PhotoPlan useAll(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos) {
		return PhotoAdjustment.useAll(plan, copy, photos);
	}

	public static PhotoPlan useAll(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		return PhotoAdjustment.useAll(plan, copy, photos, choice);
	}

	public static int countForAllPhotos(TemplateType template, int current, int photoCount) {
		return PhotoSelection.countForAllPhotos(template, current, photoCount);
	}

	public static PhotoPlan byKind(CopyResult copy, List<AdPhoto> photos) {
		return PhotoSelection.byKind(copy, photos);
	}

	public static PhotoPlan byKind(CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		return PhotoSelection.byKind(copy, photos, choice);
	}

	public static PhotoPlan balance(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos) {
		return PhotoSelection.balance(plan, copy, photos);
	}

	public static PhotoPlan balance(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		return PhotoSelection.balance(plan, copy, photos, choice);
	}

	public static Integer backdropCard(CopyResult copy, int card, Set<Integer> photoCards) {
		return PhotoAccess.backdropCard(copy, card, photoCards);
	}

	public static boolean replaceable(CopyResult copy, PhotoPlan plan, int card, AdPhoto asset) {
		return PhotoAccess.replaceable(copy, plan, card, asset);
	}

	public static boolean matchesSubject(CopyResult copy, int card, AdPhoto asset) {
		return PhotoAccess.matchesSubject(copy, card, asset);
	}
}
