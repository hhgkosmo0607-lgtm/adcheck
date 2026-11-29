package app.adcheck.ad.application.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.application.port.PhotoFocusFinder;
import app.adcheck.ad.application.port.PhotoSource;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.render.LayoutSeed;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiCaller;
import app.adcheck.support.Samples;

/** 사진을 읽는 경계에서 제품 위치·예전 사진·지운 사진 처리를 확인한다. */
class CardImagesTest {
	@Test
	void passesFocusAndLoadsRepeatedPhotoOnceWhileSkippingDeletedPhoto() {
		var focus = new PhotoFocus(0.1, 0.2, 0.3, 0.4);
		var photo = new AdPhoto(UUID.randomUUID(), null, null, AdPhoto.Kind.PRODUCT,
				"product.jpg", "image/jpeg", "제품.jpg", focus);
		var old = new AdPhoto(UUID.randomUUID(), null, null, AdPhoto.Kind.DETAIL,
				"old.jpg", "image/jpeg", "예전.jpg");
		var source = mock(PhotoSource.class);
		when(source.get("product.jpg")).thenReturn(new byte[] {1, 2});
		when(source.get("old.jpg")).thenReturn(new byte[] {3});
		var ctx = new AdContext(Samples.brand(), Samples.product(), List.of(), List.of(photo, old));
		var plan = new PhotoPlan(Map.of(1, photo.id(), 2, photo.id(), 3, old.id(), 4, UUID.randomUUID()),
				List.of(), false, null);

		var images = new CardImages(source, false).forCards(null, plan, ctx);

		assertThat(images).containsOnlyKeys(1, 2, 3);
		assertThat(images.get(1).focus()).isEqualTo(focus);
		assertThat(images.get(1).bytes()).containsExactly((byte) 1, (byte) 2);
		assertThat(images.get(1).contentType()).isEqualTo("image/jpeg");
		assertThat(images.get(2)).isSameAs(images.get(1));
		assertThat(images.get(3).focus()).isNull();
		verify(source).get("product.jpg");
		verify(source).get("old.jpg");
		verifyNoMoreInteractions(source);
	}

	@Test
	void fillsFocusOfOldPhotosOnceAndKeepsCenterWhenNotFound() {
		var user = new UserId(UUID.randomUUID());
		var known = new PhotoFocus(0.1, 0.2, 0.3, 0.4);
		var found = new PhotoFocus(0.3, 0.1, 0.4, 0.8);
		var withFocus = new AdPhoto(UUID.randomUUID(), null, null, AdPhoto.Kind.PRODUCT, "a.jpg", "image/jpeg", "a", known);
		var old = new AdPhoto(UUID.randomUUID(), null, null, AdPhoto.Kind.PRODUCT, "b.jpg", "image/jpeg", "b");
		var blind = new AdPhoto(UUID.randomUUID(), null, null, AdPhoto.Kind.SCENE, "c.jpg", "image/jpeg", "c");
		var source = mock(PhotoSource.class);
		when(source.get(any())).thenReturn(new byte[] {1});
		var finder = mock(PhotoFocusFinder.class);
		when(finder.find(eq(user), eq(old), any())).thenAnswer(inv -> {
            assertThat(AiCaller.USER.get()).isEqualTo(user);
            return found;
        });
		when(finder.find(eq(user), eq(blind), any())).thenReturn(null);
		var ctx = new AdContext(Samples.brand(), Samples.product(), List.of(), List.of(withFocus, old, blind));
		var plan = new PhotoPlan(Map.of(1, withFocus.id(), 2, old.id(), 3, old.id(), 4, blind.id()), List.of(), false, null);

		var images = new CardImages(source, false, finder).forCards(user, plan, ctx);

		assertThat(AiCaller.USER.isBound()).isFalse();
		assertThat(images.get(1).focus()).isEqualTo(known);
		assertThat(images.get(2).focus()).isEqualTo(found);
		assertThat(images.get(3)).isSameAs(images.get(2));
		assertThat(images.get(4).focus()).isNull();
		verify(finder).find(eq(user), eq(old), any());
		verify(finder).find(eq(user), eq(blind), any());
		verifyNoMoreInteractions(finder);
	}
	@Test
	void renderInputKeepsCopyBrandProductSeedAndOptions() {
		var ctx = Samples.ctx();
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		var copy = Samples.productIntro();
		var photos = new CardImages.CardPhotos(Map.of(), Set.of(1));
		var requestId = UUID.randomUUID();
		var input = new CardImages(mock(PhotoSource.class), false).renderInput(copy, brief, ctx, photos, requestId);
		assertThat(input.copy()).isSameAs(copy);
		assertThat(input.brand()).isEqualTo(ctx.brand().withColor(brief.look().color()));
		assertThat(input.product()).isEqualTo(ctx.product());
		assertThat(input.layoutSeed()).isEqualTo(LayoutSeed.of(requestId));
		assertThat(input.screens()).isEqualTo(brief.genre().screenCapture());
		assertThat(input.options()).isEqualTo(CardImages.options(brief, Set.of(1)));
	}

}
