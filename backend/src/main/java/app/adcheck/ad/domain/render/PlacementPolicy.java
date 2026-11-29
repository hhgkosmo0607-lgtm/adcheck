package app.adcheck.ad.domain.render;

import static app.adcheck.ad.domain.render.PhotoPlacement.BESIDE_LEFT;
import static app.adcheck.ad.domain.render.PhotoPlacement.BESIDE_RIGHT;
import static app.adcheck.ad.domain.render.PhotoPlacement.CAPTION;
import static app.adcheck.ad.domain.render.PhotoPlacement.CAPTION_TOP;
import static app.adcheck.ad.domain.render.PhotoPlacement.CUTOUT;
import static app.adcheck.ad.domain.render.PhotoPlacement.FULL;
import static app.adcheck.ad.domain.render.PhotoPlacement.FULL_TOP;
import static app.adcheck.ad.domain.render.PhotoPlacement.NONE;
import static app.adcheck.ad.domain.render.PhotoPlacement.OVERLAY;
import static app.adcheck.ad.domain.render.PhotoPlacement.SCREEN;
import static app.adcheck.ad.domain.render.PhotoPlacement.SHADED;
import static app.adcheck.ad.domain.render.PhotoPlacement.SIDE;
import static app.adcheck.ad.domain.render.PhotoPlacement.TOP;

import java.util.List;

import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.MixedFlow;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.look.CardStyle;

/**
 * 광고 유형(틀)·카드 역할·사진으로 {@link PhotoPlacement}를 고른다. 어떤 안을 쓰는지는 여기 한 곳에서만 정한다.
 * 같은 배치가 세 장 이어지면 다음 장을 다른 허용 배치로 바꾸는 것도 여기서 한다. 제품이 잘리거나 가리는 몫은 {@link PhotoFit}이 계산한다.
 */
public final class PlacementPolicy {
	/** 제품 넓이 중 이만큼 넘게 띠에 가리면 띠를 옮기거나 나눈다 (띠는 아래쪽이 옅어 조금은 겹쳐도 된다) */
	static final double HIDDEN_LIMIT = 0.25;
	/** 옆 글 상자는 단색이라 제품을 거의 가리지 않을 때만 쓴다 */
	static final double BESIDE_LIMIT = 0.05;

	private PlacementPolicy() {
	}

	/**
	 * 배치를 고른다:
	 * <ul>
	 * <li>표지·생활 장면: 아래 짧은 설명, 제품이 아래면 위 제목·아래 제품, 둘 다 가리면 나눔</li>
	 * <li>룩북형 사진 카드(글이 짧음): 표지까지 나누지도 띠를 깔지도 않고 사진 위에 바로, 글은 제품 반대쪽 (구매 안내는 그늘)</li>
	 * <li>제품 등장·장점: 제품 위치를 알고 한쪽이 비면 한쪽 제품·옆 짧은 글</li>
	 * <li>나머지와 제품 위치를 모르는 사진: 사진·글 분리 (세로로 긴 사진은 좌우)</li>
	 * </ul>
	 *
	 * @param shape   사진 크기와 제품 위치 (세로로 긴지, 글 자리가 제품을 가리는지 본다). 모르면 {@link PhotoShape#UNKNOWN}
	 * @param screens 사진이 화면 캡처(앱·서비스 장르)
	 */
	public static PhotoPlacement choose(TemplateType template, CardRole role, boolean photo, PhotoShape shape,
			boolean screens, RenderInput.Options options, int card) {
		if (!photo) return NONE;
		// 혼합형은 역할별 칸 비율을 쓰고, 표지·장면이 제품을 가리면 위아래로 나눈다
		if (template.usesRoleSlots()) return role.bleedsPhoto() ? band(shape, TOP) : TOP;
		if (screens) return SCREEN;
		if (options.cutout(card)) return CUTOUT;
		// 사진만 보이는 틀은 사진을 늘 꽉 채우고 짧은 글을 아래에 쓴다
		if (template.minimalPhotos()) return FULL;
		var layout = options.textLayout();
		if (role.purchaseInfo() && layout != RenderInput.TextLayout.SEPARATE) return SHADED;
		if (layout == RenderInput.TextLayout.OVERLAY) return OVERLAY;
		if (template.captionsPhotos() && layout == RenderInput.TextLayout.AUTO) return caption(shape);
		// 예시에서 고른 배치(사진 위·글 아래 순서와 사진 높이)는 위아래 분할에서만 지킬 수 있다
		var split = options.creativeChoice() != null ? TOP : split(shape);
		if (layout != RenderInput.TextLayout.AUTO) return split;
		if (role.bleedsPhoto()) return band(shape, split);
		// 다른 사진 카드는 제품 위치를 알 때만 글을 사진 위 빈 곳에 둔다
		if (!shape.focused() || options.creativeChoice() != null) return split;
		if (role.besideProduct()) return beside(shape, split);
		return split;
	}

	/** 사진 위 글은 분위기 상자·사진 자르기 장식보다 우선한다. 나눈 칸은 그대로 둔다. */
	public static boolean overlayLocked(TemplateType template, RenderInput.Options options, PhotoPlacement placement) {
		return placement.caption() || !template.usesRoleSlots() && !template.minimalPhotos()
				&& !placement.split() && placement != NONE && placement != SCREEN && placement != CUTOUT
				&& (template.captionsPhotos() || options.textLayout() == RenderInput.TextLayout.OVERLAY);
	}

	/**
	 * 광고 한 편 안에서 고른다: 같은 역할이 몇 번째인지(roleOrdinal, 1부터)도 본다.
	 * 혼합형은 세 번째 특징을 룩북 모양(표지·장면처럼 사진 꽉·띠 위 글, 제품을 많이 가리면 나눔)으로 그린다.
	 */
	public static PhotoPlacement choose(TemplateType template, CardRole role, int roleOrdinal, boolean photo, PhotoShape shape,
			boolean screens, RenderInput.Options options, int card, List<PhotoPlacement> previous) {
		if (photo && template.usesRoleSlots() && MixedFlow.featureBleeds(role, roleOrdinal)) return band(shape, TOP);
		return choose(template, role, photo, shape, screens, options, card, previous);
	}

	/** 이미 그린 세 장이 같으면 다음 장을 다른 허용 배치로 고른다. 고정 구성과 사용자 배치는 지킨다. */
	public static PhotoPlacement choose(TemplateType template, CardRole role, boolean photo, PhotoShape shape,
			boolean screens, RenderInput.Options options, int card, List<PhotoPlacement> previous) {
		PhotoPlacement picked = choose(template, role, photo, shape, screens, options, card);
		if (!photo || screens || options.cutout(card) || template.minimalPhotos() || overlayLocked(template, options, picked)
				|| options.creativeChoice() != null || options.textLayout() != RenderInput.TextLayout.AUTO) return picked;
		CardStyle style = options.cardStyle();
		if (!template.usesRoleSlots() && style != null) {
			if (style.placement() == CardStyle.Placement.SPLIT) picked = split(shape);
			if (style.placement() == CardStyle.Placement.PHOTO && role.bleedsPhoto()) picked = band(shape, TOP);
		}
		int n = previous.size();
		if (n < 3 || previous.get(n - 1) != picked || previous.get(n - 2) != picked || previous.get(n - 3) != picked)
			return picked;
		// 혼합형 설명 칸은 고정 위아래 배치만 허용한다.
		if (template.usesRoleSlots()) return picked.fullBleed() ? TOP : picked;
		// 다른 쪽으로 나눠도 제품이 기본 칸에 들어갈 때만 바꾼다
		var other = picked == TOP ? SIDE : TOP;
		return new PhotoFit(other, shape).needs() == 0 ? other : picked;
	}

	/**
	 * 사진·글을 나눌 때 위아래(TOP)와 좌우(SIDE) 중 고른다. 세로로 긴 사진은 좌우가 먼저. 먼저 쪽에서 제품이 크게 잘리지 않으면
	 * (사진 몫을 늘려서라도) 먼저 쪽, 아니면 덜 잘리는 다른 쪽, 둘 다 안 되면 먼저 쪽 (그릴 때 사진 전체 보이기로 넣는다).
	 */
	private static PhotoPlacement split(PhotoShape shape) {
		var first = shape.tall() ? SIDE : TOP;
		var second = first == TOP ? SIDE : TOP;
		if (!Double.isNaN(new PhotoFit(first, shape).needs())) return first;
		if (!Double.isNaN(new PhotoFit(second, shape).needs())) return second;
		return first;
	}

	/**
	 * 꽉 채우는 카드의 띠 위치. 제품 위치를 모르면 아래 띠. 아래 띠가 제품을 많이 가리면 위 띠,
	 * 둘 다 많이 가리면 split(없으면 덜 가리는 쪽).
	 */

	private static PhotoPlacement band(PhotoShape shape, PhotoPlacement split) {
		if (!shape.focused()) return FULL;
		// 꽉 채우면 제품이 크게 잘리는 사진(가로로 넓은 제품 등)은 나눈 칸에
		if (split != null && new PhotoFit(FULL, shape).needs() != 0) return split;
		double below = new PhotoFit(FULL, shape).hides();
		if (below <= HIDDEN_LIMIT) return FULL;
		double above = new PhotoFit(FULL_TOP, shape).hides();
		if (above <= HIDDEN_LIMIT) return FULL_TOP;
		if (split != null) return split;
		return above < below ? FULL_TOP : FULL;
	}

	/** 룩북형 글 자리: 아래가 기본, 아래 글이 제품을 많이 가리고 위 글이 덜 가리면 위 */
	private static PhotoPlacement caption(PhotoShape shape) {
		if (!shape.focused()) return CAPTION;
		double below = new PhotoFit(CAPTION, shape).hides();
		return below > HIDDEN_LIMIT && new PhotoFit(CAPTION_TOP, shape).hides() < below ? CAPTION_TOP : CAPTION;
	}

	/** 제품을 한쪽에 두고 반대쪽 빈 곳에 글 상자. 어느 쪽도 제품을 비켜 가지 못하면 split */
	private static PhotoPlacement beside(PhotoShape shape, PhotoPlacement split) {
		if (new PhotoFit(BESIDE_RIGHT, shape).needs() != 0) return split;
		if (new PhotoFit(BESIDE_RIGHT, shape).hides() <= BESIDE_LIMIT) return BESIDE_RIGHT;
		if (new PhotoFit(BESIDE_LEFT, shape).hides() <= BESIDE_LIMIT) return BESIDE_LEFT;
		return split;
	}
}
