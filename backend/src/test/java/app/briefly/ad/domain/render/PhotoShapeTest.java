package app.briefly.ad.domain.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

import app.briefly.shared.domain.PhotoFocus;

/** 사진 자르기: 제품 가운데를 겨눈 자리에 두되 사진 끝이 칸 안으로 들어오지 않는다. */
class PhotoShapeTest {

	@Test
	void tallOnlyForPhotosTallerThanTwoByThreeIsh() {
		assertThat(new PhotoShape(1100, 1650, null).tall()).isTrue();   // 2:3
		assertThat(new PhotoShape(1080, 1920, null).tall()).isTrue();   // 9:16
		assertThat(new PhotoShape(1100, 1465, null).tall()).isFalse();  // 3:4
		assertThat(new PhotoShape(1100, 733, null).tall()).isFalse();   // 가로
		assertThat(PhotoShape.UNKNOWN.tall()).isFalse();                // 크기 모름
	}

	@Test
	void focusedNeedsSizeAndFocus() {
		var focus = new PhotoFocus(0.1, 0.1, 0.2, 0.2);
		assertThat(new PhotoShape(1000, 1000, focus).focused()).isTrue();
		assertThat(new PhotoShape(0, 0, focus).focused()).isFalse();
		assertThat(new PhotoShape(1000, 1000, null).focused()).isFalse();
	}

	@Test
	void centersProductAndStopsAtPhotoEdges() {
		// 가로 사진 1600×1000을 1080×1350에 채우면 2160×1350으로 커지고 가로만 남는다
		var right = new PhotoShape(1600, 1000, new PhotoFocus(0.6, 0.3, 0.2, 0.4));
		var crop = right.crop(1080, 1350, 0.5, 0.5);
		// 제품 가운데 x=0.7 → 1512px, 칸 가운데 540px에 오도록 -972px
		assertThat(crop.left()).isCloseTo(-972, within(0.5));
		assertThat(crop.top()).isZero();
		// 오른쪽 끝 제품은 사진 끝(-1080px)에서 멈춘다
		var edge = new PhotoShape(1600, 1000, new PhotoFocus(0.85, 0.3, 0.15, 0.4)).crop(1080, 1350, 0.5, 0.5);
		assertThat(edge.left()).isCloseTo(-1080, within(0.5));
		// 왼쪽 끝 제품은 0에서 멈춘다
		var left = new PhotoShape(1600, 1000, new PhotoFocus(0, 0.3, 0.15, 0.4)).crop(1080, 1350, 0.5, 0.5);
		assertThat(left.left()).isZero();
		assertThat(crop.cssPosition()).isEqualTo("-972.0px 0.0px");
	}

	@Test
	void keepsWholeProductWhenAimIsNearBand() {
		var crop = new PhotoShape(1600, 1000, new PhotoFocus(0.3, 0.2, 0.45, 0.6))
				.crop(1080, 1350, 0.3, 0.5);
		assertThat(crop.productLeft()).isGreaterThanOrEqualTo(0);
		assertThat(crop.productRight()).isLessThanOrEqualTo(1080);
	}

	@Test
	void cutIsShareOfProductOutsideFrame() {
		// 정사각 사진을 1080×810 칸에 채우면 1080×1080, 위아래 270px가 잘린다
		var tall = new PhotoShape(1000, 1000, new PhotoFocus(0.4, 0.1, 0.2, 0.8));
		assertThat(tall.cut(1080, 810)).isCloseTo(1 - 810 / 864.0, within(1e-9));   // 제품 높이 864px 중 810px만
		assertThat(tall.cut(560, 1350)).isZero();    // 좌우로 나눈 세로 칸에는 다 들어간다
		var full = new PhotoShape(1080, 1350, new PhotoFocus(0, 0, 1, 1));
		assertThat(full.cut(1080, 1350)).isZero();
		assertThat(PhotoShape.UNKNOWN.cut(1080, 810)).isZero();
	}

	@Test
	void productBiggerThanFrameFillsWholeFrame() {
		// 제품 높이 972px > 칸 810px: 겨눈 자리(위쪽 10%)보다 제품이 칸을 다 덮는 것이 먼저 (제품이 가장 많이 보이게)
		var crop = new PhotoShape(1000, 1000, new PhotoFocus(0.4, 0.05, 0.2, 0.9)).crop(1080, 810, 0.5, 0.1, 0.07);
		assertThat(crop.productTop()).isLessThanOrEqualTo(0.5);
		assertThat(crop.productBottom()).isGreaterThanOrEqualTo(810 - 0.5);
		assertThat(crop.whole()).isFalse();
	}

	@Test
	void cropKeepsMarginAroundProduct() {
		// 제품이 위쪽 끝 가까이: 겨눈 자리(가운데)보다 여백(810×0.07≈57px)을 지키는 쪽이 먼저
		var shape = new PhotoShape(1000, 1000, new PhotoFocus(0.3, 0.06, 0.4, 0.5));
		var crop = shape.crop(1080, 810, 0.5, 0.9, 0.07);
		assertThat(crop.productTop()).isGreaterThanOrEqualTo(810 * 0.07 - 0.5);
		assertThat(crop.productBottom()).isLessThanOrEqualTo(810 - 810 * 0.07 + 0.5);
		// 여백이 다 안 들어가면 남는 만큼 위아래에 똑같이
		var big = new PhotoShape(1000, 1000, new PhotoFocus(0.3, 0.2, 0.4, 0.7)).crop(1080, 810, 0.5, 0.2, 0.07);
		assertThat(big.productTop()).isCloseTo(810 - big.productBottom(), within(0.5));
	}

	@Test
	void wholeShowsEntirePhotoCentered() {
		var whole = new PhotoShape(2000, 1000, new PhotoFocus(0.05, 0.1, 0.9, 0.8)).whole(1080, 1350);
		assertThat(whole.whole()).isTrue();
		assertThat(whole.top()).isCloseTo((1350 - 540) / 2.0, within(0.5));
		assertThat(whole.productLeft()).isGreaterThanOrEqualTo(0);
		assertThat(whole.productRight()).isLessThanOrEqualTo(1080);
		assertThat(whole.cssFit()).isEqualTo("contain");
	}

	@Test
	void coveredIsShareOfProductHeight() {
		var crop = new PhotoShape.Crop(false, 0, 0, 100, 600, 300, 1000);
		assertThat(crop.covered(0, 800, 1080, 1350)).isCloseTo(0.5, within(1e-9));
		assertThat(crop.covered(0, 0, 1080, 500)).isZero();
		assertThat(crop.covered(0, 0, 1080, 1350)).isEqualTo(1.0);
	}
}
