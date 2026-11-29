package app.adcheck.catalog.domain;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.NotFoundException;
import app.adcheck.support.Samples;

/** 맨 앞 사진이 대표, 순서 바꾸기는 그 제품의 사진 전부를 한 번씩. */
class ProductPhotosTest {
	final Asset a = photo(Asset.Kind.SCENE), b = photo(Asset.Kind.PRODUCT), c = photo(Asset.Kind.DETAIL);

	@Test void coverIsTheFirstPhotoWhateverItsKind() {
		assertThat(ProductPhotos.cover(List.of(a, b, c))).contains(a);
		assertThat(ProductPhotos.cover(List.of())).isEmpty();
	}

	@Test void defaultKindMakesTheFirstPhotoAProductShot() {
		assertThat(ProductPhotos.defaultKind(List.of())).isEqualTo(Asset.Kind.PRODUCT);
		assertThat(ProductPhotos.defaultKind(List.of(a))).isEqualTo(Asset.Kind.DETAIL);
		assertThat(ProductPhotos.defaultKind(List.of(b))).isEqualTo(Asset.Kind.SCENE);
	}

	@Test void reorderNeedsEveryPhotoOnce() {
		var all = List.of(a, b, c);
		assertThatCode(() -> ProductPhotos.requireSameSet(all, List.of(c.id(), a.id(), b.id()))).doesNotThrowAnyException();
		assertThatThrownBy(() -> ProductPhotos.requireSameSet(all, List.of(c.id(), a.id()))).isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> ProductPhotos.requireSameSet(all, List.of(a.id(), a.id(), b.id()))).isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> ProductPhotos.requireSameSet(all, List.of())).isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> ProductPhotos.requireSameSet(all, List.of(a.id(), b.id(), UUID.randomUUID())))
				.isInstanceOf(NotFoundException.class);
	}

	private static Asset photo(Asset.Kind kind) {
		return new Asset(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, kind, "x", "image/jpeg", "x");
	}
}
