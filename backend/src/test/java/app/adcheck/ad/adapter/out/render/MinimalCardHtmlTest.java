package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.PhotoKind;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.render.Palette;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.support.Samples;

/** 사진만 카드에 번호·로고·글·기기 틀이 끼어들지 않는지 확인한다. */
class MinimalCardHtmlTest {
	@Test void photoCardHasOnlyImageEvenWithAppAndCutoutOptions() {
		String html = html(new CardCopy(2, CardRole.PHOTO, PhotoKind.PRODUCT, List.of()));
		// 앱 캡처·누끼는 잘리지 않게 통째로(whole)
		assertThat(html).contains("minimal-image", "photo.jpg", "minimal-photo whole").doesNotContain("pager", "logo.png", "minimal-copy", "device");
	}
	@Test void coverEscapesNamesAndShowsBothSlotsOnlyOnce() {
		String html = html(new CardCopy(1, CardRole.COVER, PhotoKind.PRODUCT, List.of(
				new SlotCopy("title", "제품 <이름>", List.of(), false), new SlotCopy("subtitle", "브랜드", List.of(), false))));
		assertThat(html).contains("제품 &lt;이름&gt;", "브랜드", "minimal-copy").doesNotContain("pager", "logo.png", "shade");
	}
	@Test void plainPhotoFillsTheCard() {
		String html = CardHtml.build("", new CardCopy(2, CardRole.PHOTO, PhotoKind.PRODUCT, List.of()), 1, 2, Samples.brand(),
				Samples.product(), Palette.forBrand(null), "photo.jpg", null, "fixed", TemplateType.PHOTO_ONLY, null, false,
				RenderInput.Options.DEFAULT, null);
		assertThat(html).contains("class=\"card minimal-photo\"").doesNotContain("whole");
	}
	private String html(CardCopy card) {
		return CardHtml.build("", card, 1, 2, Samples.brand(), Samples.product(), Palette.forBrand(null), "photo.jpg",
				"logo.png", "fixed", TemplateType.PHOTO_ONLY, null, true,
				new RenderInput.Options(RenderInput.TextLayout.SEPARATE, true, java.util.Set.of(1, 2)), "bubble");
	}
}
