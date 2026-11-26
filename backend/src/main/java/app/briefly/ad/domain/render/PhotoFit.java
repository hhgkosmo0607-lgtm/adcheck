package app.briefly.ad.domain.render;

import static app.briefly.ad.domain.render.PhotoPlacement.SIDE;
import static app.briefly.ad.domain.render.PhotoPlacement.TOP;

import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.CardRole;

/**
 * 한 배치에 사진을 넣는 계산: 글 자리가 제품을 가리는 몫, 제품이 크게 잘리지 않는 사진 칸 몫, 실제 칸에 넣는 자르기.
 * 칸 크기는 {@link LayoutSpec}을 쓴다.
 *
 * @param placement 배치
 * @param shape     사진 크기와 제품 위치
 */
public record PhotoFit(PhotoPlacement placement, PhotoShape shape) {
	/** 제품 둘레 여백 (칸 짧은 변의 몫). 자를 때 들어가면 이만큼 띄우고, 안 들어가면 남는 만큼만 */
	static final double MARGIN = 0.07;
	/** 꽉 채워 잘랐을 때 제품 넓이 중 이만큼 넘게 잘리면 다른 배치·칸 몫을 찾고, 나눈 칸에서 그래도 안 되면 사진 전체를 보인다 */
	static final double CUT_LIMIT = 0.25;
	/** 나눈 칸의 사진 몫을 늘려 볼 단계 (글 칸 최대 몫을 그만큼 낮춘다). 기본 칸은 {@link LayoutSpec#TOP_PHOTO_GUESS}·{@link LayoutSpec#SIDE_PHOTO_GUESS}로 어림한다. 70%가 넘으면 글 칸이 너무 좁다 */
	private static final double[] TOP_SHARES = {0.65, 0.70}, SIDE_SHARES = {0.55, 0.62, 0.70};
	private static final double CARD_W = LayoutSpec.WIDTH, CARD_H = LayoutSpec.HEIGHT;

	/** 카드에 꽉 채워 제품 쪽으로 잘랐을 때 이 배치의 글 자리가 제품을 가리는 몫 (0~1) */
	double hides() {
		var text = placement.text();
		if (text == null) return 0;
		return crop(CARD_W, CARD_H).covered(text.x0() * CARD_W, text.y0() * CARD_H, text.x1() * CARD_W, text.y1() * CARD_H);
	}

	/** 제품 위치를 아는 사진을 꽉 채워 여백 없이 자른다 (글 자리가 제품을 가리는지 볼 때) */
	PhotoShape.Crop crop(double frameW, double frameH) {
		return shape.crop(frameW, frameH, placement.aimX(), placement.aimY());
	}

	/**
	 * 제품 위치를 아는 사진을 실제 사진 칸(frameW×frameH)에 넣는다. 흐린 띠 없이 꽉 채워 자르는 것이 먼저다:
	 * 제품 가운데를 글이 없는 쪽에 두고 (아래 띠·그늘·아래 글이면 위쪽, 위 띠·위 글이면 아래쪽, 옆 글이면 반대쪽,
	 * 위아래로 나눈 칸이면 가운데보다 조금 위) 둘레 여백은 들어가는 만큼만 둔다. 꽉 채우는 카드(표지·장면·옆 글·룩북형·사진 위)는
	 * 제품 끝이 잘려도 늘 꽉 채운다. 나눈 사진 칸에서 제품이 크게(CUT_LIMIT 넘게) 잘릴 때만 사진 전체를 보인다(빈 곳은 흐린 같은 사진).
	 */
	public PhotoShape.Crop fit(double frameW, double frameH) {
		if (placement.split() && shape.cut(frameW, frameH) > CUT_LIMIT) return shape.whole(frameW, frameH);
		return shape.crop(frameW, frameH, placement.aimX(), placement.aimY(), MARGIN);
	}

	/**
	 * 나눈 칸의 사진 몫(카드 높이·너비의 비율) 범위. 글 칸은 글 양에 맞춰 줄지만 사진 칸은 이 범위 안에서만 커진다:
	 * <ul>
	 * <li>최소: 제품이 기본 칸에서 크게 잘려 칸을 늘려야 덜 잘리면 그 몫, 아니면 0</li>
	 * <li>최대: 사진이 확대 없이 나눈 방향 끝까지 들어가는 몫({@link PhotoShape#heightAt}·{@link PhotoShape#widthAt}). 칸이 그보다 크면 사진을 키워 채워야 해
	 * 좌우 끝(좌우 분할은 위아래 끝)이 잘리므로, 그 대신 글 칸을 남긴다. 그래서 칸과 사진 비율이 달라 꼭 잘라야 하면 나눈 방향과 다른 쪽
	 * (위아래 분할이면 위아래 배경)이 잘린다. 제품이 들어가야 하는 최소가 더 크면 최소를 따른다</li>
	 * </ul>
	 * 혼합형은 장점 카드만 조절하고, 다른 역할의 고정 칸·예시에서 고른 사진 높이·누끼 등 다른 배치는 지킨다 ({@link PhotoRoom#ANY}).
	 */
	public PhotoRoom room(TemplateType template, RenderInput.Options options) {
		return room(template, options, null);
	}

	/** 혼합형은 장점 카드만 글 양·사진 모양에 맞춰 사진 몫을 바꾼다. */
	public PhotoRoom room(TemplateType template, RenderInput.Options options, CardRole role) {
		if (template.usesRoleSlots() && (role == null || !role.adaptsPhotoPanel())
				|| options.creativeChoice() != null || (placement != TOP && placement != SIDE)) return PhotoRoom.ANY;
		double needs = needs();
		double least = Double.isNaN(needs) ? 0 : needs;
		// 혼합형 장점은 가로로 넓은 사진도 사진 칸을 글에 맞춰 늘리고, 남는 위아래는 흐린 같은 사진으로 채운다 (확대해 자르지 않는다)
		if (template.usesRoleSlots()) return new PhotoRoom(least, 1);
		double extent = placement == TOP ? shape.heightAt(CARD_W) / CARD_H : shape.widthAt(CARD_H) / CARD_W;
		return new PhotoRoom(least, Double.isNaN(extent) ? 1 : Math.max(least, Math.min(1, extent)));
	}

	/** 꽉 채워 잘라도 제품이 크게(CUT_LIMIT 넘게) 잘리지 않으면 0, 사진 몫을 늘려야 그러면 그 몫, 늘려도 크게 잘리면 NaN */
	double needs() {
		if (shape.cut(frameW(0), frameH(0)) <= CUT_LIMIT) return 0;
		double[] shares = placement == TOP ? TOP_SHARES : placement == SIDE ? SIDE_SHARES : new double[0];
		for (double share : shares)
			if (shape.cut(frameW(share), frameH(share)) <= CUT_LIMIT) return share;
		return Double.NaN;
	}

	/** 사진 칸 너비(px). share는 나눈 칸의 사진 몫(0이면 기본) */
	private double frameW(double share) {
		if (placement == SIDE) return share > 0 ? share * CARD_W : LayoutSpec.SIDE_PHOTO_GUESS;
		return CARD_W;
	}

	/** 사진 칸 높이(px). 위아래 분할 기본은 글 칸이 글에 맞춰 줄기 전의 어림값 (실제 칸은 그린 뒤 재서 {@link #fit}으로 자른다) */
	private double frameH(double share) {
		if (placement == TOP) return share > 0 ? share * CARD_H : LayoutSpec.TOP_PHOTO_GUESS;
		return CARD_H;
	}
}
