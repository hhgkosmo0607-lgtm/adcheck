package app.adcheck.ad.domain.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.Set;
import java.util.List;
import app.adcheck.ad.domain.look.CardStyle;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.look.CreativeChoice;
import app.adcheck.shared.domain.PhotoFocus;

/** 사진·글 배치 고르기: 기본은 나누고, 표지·장면만 꽉 채우고(띠는 제품 반대쪽), 구매 안내·혜택은 그늘, 사용자 선택을 따른다. */
class PhotoPlacementTest {
	private static final TemplateType INTRO = TemplateType.PRODUCT_INTRO;
	private static final RenderInput.Options AUTO = RenderInput.Options.DEFAULT;
	private static final RenderInput.Options OVERLAY = new RenderInput.Options(RenderInput.TextLayout.OVERLAY, true, Set.of());
	private static final RenderInput.Options SEPARATE = new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, Set.of());

	private static final PhotoShape PLAIN = PhotoShape.UNKNOWN;
	private static final PhotoShape TALL = new PhotoShape(1000, 1500, null);

    @Test
    void fourthRepeatedPlacementChangesButFixedChoicesStay() {
        var history = List.of(PhotoPlacement.TOP, PhotoPlacement.TOP, PhotoPlacement.TOP);
        assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, true, PLAIN, false, AUTO, 4, history)).isEqualTo(PhotoPlacement.SIDE);
        assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, true, PLAIN, false, AUTO, 3, history.subList(0, 2))).isEqualTo(PhotoPlacement.TOP);
        assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, true, PLAIN, false, SEPARATE, 4, history)).isEqualTo(PhotoPlacement.TOP);
        assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, true, PLAIN, true, AUTO, 4, history)).isEqualTo(PhotoPlacement.SCREEN);
        assertThat(PlacementPolicy.choose(TemplateType.MIXED, CardRole.BENEFIT, true, PLAIN, false, AUTO, 4, history)).isEqualTo(PhotoPlacement.TOP);
        assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, false, PLAIN, false, AUTO, 4, history)).isEqualTo(PhotoPlacement.NONE);
    }

    @Test
    void stylePreferenceUsesAllowedPlacements() {
        var clean = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, Set.of(), null, null, null, CardStyle.CLEAN);
        assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, PLAIN, false, clean, 1, List.of())).isEqualTo(PhotoPlacement.TOP);
        var emotional = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, Set.of(), null, null, null, CardStyle.EMOTIONAL);
        assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, PLAIN, false, emotional, 1, List.of())).isEqualTo(PhotoPlacement.FULL);
    }

	@Test
	void autoSplitsPhotoCardsAndKeepsCoverAndSceneFullBleed() {
		assertThat(choose(CardRole.BENEFIT, false, AUTO)).isEqualTo(PhotoPlacement.TOP);
		assertThat(choose(CardRole.BENEFIT, true, AUTO)).isEqualTo(PhotoPlacement.SIDE);
		assertThat(choose(CardRole.COVER, true, AUTO)).isEqualTo(PhotoPlacement.FULL);
		assertThat(choose(CardRole.SCENE, false, AUTO)).isEqualTo(PhotoPlacement.FULL);
		assertThat(choose(CardRole.CTA, false, AUTO)).isEqualTo(PhotoPlacement.SHADED);
		assertThat(choose(CardRole.TERMS, false, AUTO)).isEqualTo(PhotoPlacement.SHADED);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, false, PLAIN, false, AUTO, 3)).isEqualTo(PhotoPlacement.NONE);
	}

	@Test
	void userChoiceWins() {
		assertThat(choose(CardRole.COVER, false, OVERLAY)).isEqualTo(PhotoPlacement.OVERLAY);
		assertThat(choose(CardRole.BENEFIT, false, OVERLAY)).isEqualTo(PhotoPlacement.OVERLAY);
		assertThat(choose(CardRole.CTA, false, OVERLAY)).isEqualTo(PhotoPlacement.SHADED);
		assertThat(choose(CardRole.COVER, false, SEPARATE)).isEqualTo(PhotoPlacement.TOP);
		assertThat(choose(CardRole.CTA, true, SEPARATE)).isEqualTo(PhotoPlacement.SIDE);
		var cutout = new RenderInput.Options(RenderInput.TextLayout.OVERLAY, true, Set.of(3));
		assertThat(choose(CardRole.CTA, false, cutout)).isEqualTo(PhotoPlacement.CUTOUT);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, true, TALL, true, AUTO, 3)).isEqualTo(PhotoPlacement.SCREEN);
		// 예시에서 고른 배치는 위아래 순서를 지켜야 해서 세로로 긴 사진도 좌우로 나누지 않는다
		var creative = new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, Set.of(),
				new CreativeChoice("choice-v1", CreativeChoice.Direction.PHOTO, Set.of(CreativeChoice.Preference.BIG_PHOTO),
						CreativeChoice.Layout.PHOTO_FIRST));
		assertThat(choose(CardRole.BENEFIT, true, creative)).isEqualTo(PhotoPlacement.TOP);
	}

	@Test
	void mixedUsesRoleLayout() {
		for (var role : CardRole.values()) {
			var expected = role == CardRole.COVER || role == CardRole.SCENE ? PhotoPlacement.FULL : PhotoPlacement.TOP;
			assertThat(PlacementPolicy.choose(TemplateType.MIXED, role, true, TALL, false, AUTO, 1)).as(role.name()).isEqualTo(expected);
		}
		assertThat(PlacementPolicy.choose(TemplateType.MIXED, CardRole.QUOTE, false, PLAIN, false, AUTO, 1)).isEqualTo(PhotoPlacement.NONE);
	}

	@Test
	void bandMovesAwayFromProductAndSplitsWhenBothSidesHide() {
		// 3:4 사진, 제품이 위·가운데·아래·전체
		var top = shape(1200, 1600, new PhotoFocus(0.3, 0.05, 0.4, 0.3));
		var bottom = shape(1200, 1600, new PhotoFocus(0.3, 0.65, 0.4, 0.3));
		var whole = shape(1200, 1600, new PhotoFocus(0.1, 0.1, 0.8, 0.85));
		assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, top, false, AUTO, 1)).isEqualTo(PhotoPlacement.FULL);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, bottom, false, AUTO, 1)).isEqualTo(PhotoPlacement.FULL_TOP);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.SCENE, true, whole, false, AUTO, 1)).isEqualTo(PhotoPlacement.TOP);
		// 세로로 긴 사진은 좌우로 나눈다
		var tallWhole = shape(1000, 1500, new PhotoFocus(0.1, 0.05, 0.8, 0.9));
		assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, tallWhole, false, AUTO, 1)).isEqualTo(PhotoPlacement.SIDE);
		// 혼합형도 위아래 모두 가리면 나누고, 제품 위치를 모르면 아래 띠 그대로
		assertThat(PlacementPolicy.choose(TemplateType.MIXED, CardRole.COVER, true, bottom, false, AUTO, 1)).isEqualTo(PhotoPlacement.FULL_TOP);
		assertThat(PlacementPolicy.choose(TemplateType.MIXED, CardRole.COVER, true, whole, false, AUTO, 1)).isEqualTo(PhotoPlacement.TOP);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, new PhotoShape(1200, 1600, null), false, AUTO, 1)).isEqualTo(PhotoPlacement.FULL);
		// 사용자가 고른 배치는 제품 위치보다 앞선다
		assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, bottom, false, OVERLAY, 1)).isEqualTo(PhotoPlacement.OVERLAY);
	}

	@Test
	void cropPutsProductAwayFromBand() {
		var bottom = shape(1200, 1600, new PhotoFocus(0.3, 0.65, 0.4, 0.3));
		var crop = new PhotoFit(PhotoPlacement.FULL_TOP, bottom).crop(1080, 1350);
		assertThat(crop.covered(0, 0, 1080, 1350 * 0.38)).isLessThanOrEqualTo(PlacementPolicy.HIDDEN_LIMIT);
		assertThat(crop.productTop()).isGreaterThanOrEqualTo(0);
		assertThat(crop.productBottom()).isLessThanOrEqualTo(1350);
	}

	@Test
	void shortFeatureCopyUsesEmptySideAndLongCopySplits() {
		var left = shape(1200, 1600, new PhotoFocus(0.05, 0.2, 0.25, 0.5));
		var right = shape(1200, 1600, new PhotoFocus(0.7, 0.2, 0.25, 0.5));
		assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, true, left, false, AUTO, 2)).isEqualTo(PhotoPlacement.BESIDE_RIGHT);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.PRODUCT, true, right, false, AUTO, 2)).isEqualTo(PhotoPlacement.BESIDE_LEFT);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.HOW_TO, true, left, false, AUTO, 2)).isEqualTo(PhotoPlacement.TOP);
		assertThat(PlacementPolicy.choose(TemplateType.FASHION_LOOK, CardRole.BENEFIT, true, left, false, AUTO, 2)).isEqualTo(PhotoPlacement.CAPTION);
		assertThat(PhotoPlacement.BESIDE_LEFT.roomier()).isEqualTo(PhotoPlacement.TOP);
	}

	/** 룩북형 사진 카드는 표지까지 나누지도 띠를 깔지도 않고 사진 위에 바로, 글은 제품 반대쪽. 구매 안내·사용자 선택은 그대로 */
	@Test
	void lookbookCaptionsPhotoWithoutBandsOrSplits() {
		var look = TemplateType.FASHION_LOOK;
		var top = shape(1200, 1600, new PhotoFocus(0.3, 0.1, 0.4, 0.4));
		var bottom = shape(1200, 1600, new PhotoFocus(0.3, 0.6, 0.4, 0.32));
		var wide = shape(1600, 1000, new PhotoFocus(0.04, 0.34, 0.92, 0.32));
		for (var role : List.of(CardRole.COVER, CardRole.PRODUCT, CardRole.BENEFIT)) {
			assertThat(PlacementPolicy.choose(look, role, true, PLAIN, false, AUTO, 2)).isEqualTo(PhotoPlacement.CAPTION);
			assertThat(PlacementPolicy.choose(look, role, true, TALL, false, AUTO, 2)).isEqualTo(PhotoPlacement.CAPTION);
			assertThat(PlacementPolicy.choose(look, role, true, top, false, AUTO, 2)).isEqualTo(PhotoPlacement.CAPTION);
			assertThat(PlacementPolicy.choose(look, role, true, bottom, false, AUTO, 2)).isEqualTo(PhotoPlacement.CAPTION_TOP);
			// 꽉 채우면 잘리는 제품도 나누지 않는다 (그릴 때도 흐린 띠 없이 꽉 채운다)
			assertThat(PlacementPolicy.choose(look, role, true, wide, false, AUTO, 2)).isEqualTo(PhotoPlacement.CAPTION);
			assertThat(new PhotoFit(PhotoPlacement.CAPTION, wide).fit(1080, 1350).whole()).isFalse();
		}
		assertThat(PlacementPolicy.choose(look, CardRole.CTA, true, PLAIN, false, AUTO, 6)).isEqualTo(PhotoPlacement.SHADED);
		assertThat(PlacementPolicy.choose(look, CardRole.BENEFIT, true, PLAIN, false, SEPARATE, 3)).isEqualTo(PhotoPlacement.TOP);
		assertThat(PlacementPolicy.choose(look, CardRole.BENEFIT, true, PLAIN, false, OVERLAY, 3)).isEqualTo(PhotoPlacement.OVERLAY);
		// 같은 배치가 이어져도, 분위기가 '나눔'이어도 바꾸지 않는다
		var history = List.of(PhotoPlacement.CAPTION, PhotoPlacement.CAPTION, PhotoPlacement.CAPTION);
		var clean = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, Set.of(), null, null, null, CardStyle.CLEAN);
		assertThat(PlacementPolicy.choose(look, CardRole.BENEFIT, true, PLAIN, false, AUTO, 5, history)).isEqualTo(PhotoPlacement.CAPTION);
		assertThat(PlacementPolicy.choose(look, CardRole.BENEFIT, true, PLAIN, false, clean, 5, List.of())).isEqualTo(PhotoPlacement.CAPTION);
		assertThat(PhotoPlacement.CAPTION.roomier()).isEqualTo(PhotoPlacement.CAPTION);
		assertThat(PhotoPlacement.CAPTION.crops()).isTrue();
		// 제품은 글 반대쪽에 둔다
		assertThat(new PhotoFit(PhotoPlacement.CAPTION_TOP, bottom).crop(1080, 1350).covered(0, 0, 1080, 1350 * 0.3)).isZero();
	}

	@Test
	void splitPicksSideWhereProductFits() {
		// 10:13 사진의 세로로 긴 제품(병): 위아래로 나누면 사진 몫을 70%로 늘려도 25% 넘게 잘려 좌우로
		var bottle = shape(1000, 1300, new PhotoFocus(0.4, 0.05, 0.2, 0.9));
		assertThat(PlacementPolicy.choose(INTRO, CardRole.HOW_TO, true, bottle, false, AUTO, 2)).isEqualTo(PhotoPlacement.SIDE);
		// 조금(25% 이하)만 잘리는 제품은 배치를 바꾸지 않는다
		var shortBottle = shape(1000, 1000, new PhotoFocus(0.4, 0.08, 0.2, 0.84));
		assertThat(PlacementPolicy.choose(INTRO, CardRole.HOW_TO, true, shortBottle, false, AUTO, 2)).isEqualTo(PhotoPlacement.TOP);
		// 가로로 넓은 제품(소파)은 꽉 채우는 표지에서 양 끝이 잘려 위아래로 나눈다
		var sofa = shape(1600, 1000, new PhotoFocus(0.15, 0.3, 0.7, 0.4));
		assertThat(PlacementPolicy.choose(INTRO, CardRole.COVER, true, sofa, false, AUTO, 1)).isEqualTo(PhotoPlacement.TOP);
		assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, true, sofa, false, AUTO, 2)).isEqualTo(PhotoPlacement.TOP);
		// 작은 제품은 그대로
		var small = shape(1200, 1600, new PhotoFocus(0.45, 0.45, 0.1, 0.1));
		assertThat(PlacementPolicy.choose(INTRO, CardRole.HOW_TO, true, small, false, AUTO, 2)).isEqualTo(PhotoPlacement.TOP);
	}

	@Test
	void roomGrowsPhotoFrameOnlyWhenNeeded() {
		// 3:4 사진의 큰 제품(높이 1094px): 기본 60%(810px)에는 26% 잘려 65%(878px)로
		var big = shape(1200, 1600, new PhotoFocus(0.2, 0.12, 0.6, 0.76));
		assertThat(new PhotoFit(PhotoPlacement.TOP, big).room(INTRO, AUTO).least()).isEqualTo(0.65);
		assertThat(new PhotoFit(PhotoPlacement.TOP, big).room(TemplateType.MIXED, AUTO)).isEqualTo(PhotoRoom.ANY);
		assertThat(new PhotoFit(PhotoPlacement.TOP, shape(1200, 1600, new PhotoFocus(0.4, 0.4, 0.2, 0.2))).room(INTRO, AUTO).least()).isZero();
		assertThat(new PhotoFit(PhotoPlacement.TOP, new PhotoShape(1200, 1600, null)).room(INTRO, AUTO).least()).isZero();
		// 세로 사진은 사진 칸이 커져도 확대되지 않아 최대 제한이 없다
		assertThat(new PhotoFit(PhotoPlacement.TOP, new PhotoShape(1200, 1600, null)).room(INTRO, AUTO).limits()).isFalse();
	}

	@Test
	void roomKeepsWidePhotoFromZoomingIntoItsEdges() {
		// 3:2 가로 사진(위치 없음): 가로 1080에 맞추면 높이 720px = 카드 높이의 53%. 그보다 높은 칸이면 확대돼 좌우가 잘린다
		var wide = new PhotoShape(1100, 733, null);
		var room = new PhotoFit(PhotoPlacement.TOP, wide).room(INTRO, AUTO);
		assertThat(room.least()).isZero();
		assertThat(room.most()).isCloseTo(720.0 / 1350, offset(0.005));
		assertThat(room.limits()).isTrue();
		// 제품이 들어가야 하는 최소가 더 크면 최소를 따른다
		assertThat(new PhotoRoom(0.7, 0.7).withoutLeast()).isEqualTo(new PhotoRoom(0, 0.7));
		// 크기를 모르면 제한 없음, 누끼·꽉 채운 배치는 다루지 않는다
		assertThat(new PhotoFit(PhotoPlacement.TOP, PhotoShape.UNKNOWN).room(INTRO, AUTO)).isEqualTo(PhotoRoom.ANY);
		assertThat(new PhotoFit(PhotoPlacement.CUTOUT, wide).room(INTRO, AUTO)).isEqualTo(PhotoRoom.ANY);
		assertThat(new PhotoFit(PhotoPlacement.FULL, wide).room(INTRO, AUTO)).isEqualTo(PhotoRoom.ANY);
		// 좌우 분할의 세로 사진(2:3)은 높이 1350에 맞추면 가로 900px(83%)라 글 칸 최소(30%)가 먼저 막는다
		assertThat(new PhotoFit(PhotoPlacement.SIDE, new PhotoShape(1100, 1650, null)).room(INTRO, AUTO).most()).isGreaterThan(0.7);
	}

	@Test
	void fitFillsFrameAndShowsWholePhotoOnlyInSplitWhenProductIsMostlyCut() {
		var sofa = shape(1600, 1000, new PhotoFocus(0.15, 0.3, 0.7, 0.4));
		// 꽉 채우는 카드는 제품 끝이 잘려도 흐린 띠 없이 꽉 채운다
		for (var full : List.of(PhotoPlacement.FULL, PhotoPlacement.FULL_TOP, PhotoPlacement.CAPTION, PhotoPlacement.BESIDE_LEFT,
				PhotoPlacement.OVERLAY, PhotoPlacement.SHADED))
			assertThat(new PhotoFit(full, sofa).fit(1080, 1350).whole()).as(full.name()).isFalse();
		var crop = new PhotoFit(PhotoPlacement.TOP, sofa).fit(1080, 810);
		assertThat(crop.whole()).isFalse();
		assertThat(crop.productLeft()).isGreaterThanOrEqualTo(0);
		assertThat(crop.productRight()).isLessThanOrEqualTo(1080);
		// 나눈 칸도 조금(25% 이하) 잘리는 제품은 꽉 채우고, 크게 잘릴 때만 사진 전체
		var bottle = shape(1000, 1000, new PhotoFocus(0.4, 0.08, 0.2, 0.84));
		assertThat(new PhotoFit(PhotoPlacement.TOP, bottle).fit(1080, 810).whole()).isFalse();
		assertThat(new PhotoFit(PhotoPlacement.TOP, bottle).fit(1080, 540).whole()).isTrue();
		assertThat(new PhotoFit(PhotoPlacement.SIDE, sofa).fit(560, 1350).whole()).isTrue();
	}

	private static PhotoShape shape(int w, int h, PhotoFocus focus) {
		return new PhotoShape(w, h, focus);
	}

	private static PhotoPlacement choose(CardRole role, boolean tall, RenderInput.Options options) {
		return PlacementPolicy.choose(INTRO, role, true, tall ? TALL : PLAIN, false, options, 3);
	}
	@Test
	void mixedOnlyAdaptsBenefitPhotoRoom() {
		var fit = new PhotoFit(PhotoPlacement.TOP, new PhotoShape(1600, 900, null));
		for (var role : CardRole.values()) {
			var room = fit.room(TemplateType.MIXED, AUTO, role);
			if (role == CardRole.BENEFIT) {
				// 가로로 넓은 사진도 사진 칸을 글에 맞춰 늘린다 (남는 곳은 렌더러가 흐린 같은 사진으로 채운다)
				assertThat(room.most()).isEqualTo(1.0);
			} else {
				assertThat(room).as(role.name()).isEqualTo(PhotoRoom.ANY);
			}
		}
	}


    @Test
    void overlayDecorationPolicyRespectsTemplateAndExplicitLayout() {
        for (var style : CardStyle.values()) {
            for (var layout : RenderInput.TextLayout.values()) {
                var options = new RenderInput.Options(layout, true, Set.of(), null, null, null, style);
                for (var placement : PhotoPlacement.values()) {
                    boolean photoText = placement == PhotoPlacement.OVERLAY || placement == PhotoPlacement.SHADED
                            || placement.fullBleed() || placement.beside();
                    assertThat(PlacementPolicy.overlayLocked(TemplateType.PRODUCT_INTRO, options, placement))
                            .as("%s %s %s", style, layout, placement)
                            .isEqualTo(placement.caption() || photoText && layout == RenderInput.TextLayout.OVERLAY);
                }
                var chosen = PlacementPolicy.choose(TemplateType.FASHION_LOOK, CardRole.COVER, true,
                        PhotoShape.UNKNOWN, false, options, 1, List.of());
                if (layout != RenderInput.TextLayout.SEPARATE)
                    assertThat(PlacementPolicy.overlayLocked(TemplateType.FASHION_LOOK, options, chosen)).isTrue();
                if (layout == RenderInput.TextLayout.OVERLAY)
                    assertThat(PlacementPolicy.choose(TemplateType.PRODUCT_INTRO, CardRole.COVER, true,
                            PhotoShape.UNKNOWN, false, options, 1, List.of())).isEqualTo(PhotoPlacement.OVERLAY);
                assertThat(PlacementPolicy.overlayLocked(TemplateType.MIXED, options, PhotoPlacement.TOP)).isFalse();
            }
        }
    }

	/** 혼합형 세 번째 특징은 배치 정책 한 곳에서 룩북 모양(사진 꽉)으로 고른다. 첫 특징은 나눈 칸 */
	@Test
	void mixedThirdFeatureBleedsFromPolicy() {
		var first = PlacementPolicy.choose(TemplateType.MIXED, CardRole.BENEFIT, 1, true, PLAIN, false, AUTO, 2, List.of());
		var third = PlacementPolicy.choose(TemplateType.MIXED, CardRole.BENEFIT, 3, true, PLAIN, false, AUTO, 6, List.of());
		assertThat(first).isEqualTo(PhotoPlacement.TOP);
		assertThat(third.fullBleed()).isTrue();
		assertThat(PlacementPolicy.choose(INTRO, CardRole.BENEFIT, 3, true, PLAIN, false, AUTO, 6, List.of()).fullBleed()).isFalse();
	}
}
