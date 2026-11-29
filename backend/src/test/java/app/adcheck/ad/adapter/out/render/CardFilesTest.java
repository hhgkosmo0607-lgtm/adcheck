package app.adcheck.ad.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.render.RenderInput;
import app.adcheck.support.Samples;

/** 실제 광고에서 발견한 다른 제품의 흐린 배경을 크로미움 없이 확인한다. */
class CardFilesTest {
	@Test
	void missingProductHasNoBackdropAndEachProductUsesItsOwnPhoto() {
		var original = Samples.productIntro();
		var subject = new AdSubject(AdSubject.Mode.PRODUCTS, null, null,
				List.of(Samples.PRODUCT_ID, new UUID(0, 2)), List.of());
		var copy = new CopyResult(original.template(), original.cards(), original.caption(), original.hashtags(), List.of(), subject);
		var knit = new RenderInput.Image(new byte[] {1}, "image/jpeg");
		var pants = new RenderInput.Image(new byte[] {2}, "image/jpeg");
		var files = new CardFiles();
		var missing = new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(1, knit, 2, knit), null);
		assertThat(files.backdrop(missing, 5)).isNull();
		assertThat(files.backdrop(missing, 6)).isNull();
		assertThat(files.backdrop(missing, 7)).isNull();
		assertThat(files.backdrop(missing, 3)).isNotNull();
		var complete = new RenderInput(copy, Samples.brand(), Samples.product(), Map.of(1, knit, 2, knit, 5, pants), null);
		String url = files.backdrop(complete, 6);
		assertThat(files.files().get(url.substring(CardHtml.ORIGIN.length()))).isSameAs(pants);
	}

	@Test
	void singleProductStillUsesCoverOrFirstPhotoForBackdrop() {
		var photo = new RenderInput.Image(new byte[] {1}, "image/jpeg");
		for (int source : List.of(1, 3)) {
			var in = new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(source, photo), null);
			var files = new CardFiles();
			String url = files.backdrop(in, 6);
			assertThat(files.files().get(url.substring(CardHtml.ORIGIN.length()))).isSameAs(photo);
		}
	}

	/** 사진 없는 광고에서 배경 고르기가 멈추던 것 (렌더링 테스트에서 발견) */
	@Test
	void noPhotosMeansNoBackdrop() {
		var in = new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(), null);
		assertThat(new CardFiles().backdrop(in, 1)).isNull();
	}
}
