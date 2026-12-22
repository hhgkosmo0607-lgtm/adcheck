package app.adcheck.page.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.adapter.in.web.PageController.SectionPhoto;
import app.adcheck.page.application.BlogPhotos;
import app.adcheck.page.application.EditPage;
import app.adcheck.page.application.PageImages;
import app.adcheck.page.application.PageQueries;
import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.PageReport;
import app.adcheck.page.domain.Section;
import app.adcheck.page.domain.SectionKind;
import app.adcheck.platform.storage.SignedUrls;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;
import app.adcheck.support.DemoStockPhotos;
import app.adcheck.support.Samples;

class BlogPhotoEndpointTest {
	private final PageStore store = mock(PageStore.class);
	private final ProductSheets catalog = mock(ProductSheets.class);
	private final UserId user = new UserId(UUID.randomUUID());
	private final UUID id = UUID.randomUUID();
	private final UUID productPhoto = UUID.randomUUID();
	private final UUID pending = UUID.randomUUID();
	private final BlogPhotos photos = new BlogPhotos(new DemoStockPhotos());
	private final Page requested = Page.requested(id, Samples.BRAND_ID, Samples.PRODUCT_ID, PageKind.BLOG, PageOptions.defaults());
	private PageController controller;

	private PageController controller(BlogPhotos stock) {
		var urls = mock(SignedUrls.class);
		when(urls.url(eq("product.jpg"), any())).thenReturn("/signed");
		return new PageController(null, new PageQueries(store, catalog), new EditPage(store, catalog, mock(PageImages.class), stock), urls);
	}

	@BeforeEach
	void setUp() {
		var sample = Samples.sheet();
		when(catalog.sheet(user, Samples.PRODUCT_ID)).thenReturn(new ProductSheet(sample.brand(), sample.product(), sample.facts(),
				List.of(new ProductSheet.Photo(productPhoto, "product.jpg", "image/jpeg"),
						new ProductSheet.Photo(pending, "pending.jpg", "image/jpeg", true))));
		var intro = new Section(SectionKind.INTRO, null, productPhoto, List.of(Block.text("도입")));
		var body = new Section(SectionKind.BODY, null, null, List.of(Block.text("본문")), "summer sky", null);
		var draft = photos.fill(new PageDraft("제목", List.of(intro, body, body.withPhoto(productPhoto))));
		when(store.find(user, id)).thenReturn(Optional.of(requested.finished(draft, PageReport.NONE, List.of(), List.of())));
		when(store.save(eq(user), any())).thenReturn(true);
		controller = controller(photos);
	}

	@Test
	void returnsOnlyAvailableProductPhotosAndCanReplaceOrClearStock() {
		var before = controller.get(user, id);
		assertThat(before.photos()).extracting(PageViews.PagePhoto::id).containsExactly(productPhoto);
		var next = controller.anotherStockPhoto(user, id, 1).sections().get(1);
		assertThat(next.stockPhoto()).isNotNull().isNotEqualTo(before.sections().get(1).stockPhoto());
		assertThat(next.photoId()).isNull();
		var replaced = controller.changeSectionPhoto(user, id, 1, new SectionPhoto(productPhoto)).sections().get(1);
		assertThat(replaced.photoUrl()).isEqualTo("/signed");
		assertThat(replaced.stockPhoto()).isNull();
		var removed = controller.changeSectionPhoto(user, id, 1, new SectionPhoto(null)).sections().get(1);
		assertThat(removed.stockPhoto()).isNull();
		assertThat(removed.photoUrl()).isNull();
		assertThat(controller.changeSectionPhoto(user, id, 0, new SectionPhoto(null)).sections().getFirst().photoId()).isNull();
	}

	@Test
	void noAlternativeBadIndicesUnrelatedPhotosAndOtherUsersNeverWrite() {
		for (int index : List.of(-1, 0, 2, 3))
			assertThatThrownBy(() -> controller.anotherStockPhoto(user, id, index)).isInstanceOf(BadRequestException.class);
		for (UUID invalid : List.of(UUID.randomUUID(), pending))
			assertThatThrownBy(() -> controller.changeSectionPhoto(user, id, 1, new SectionPhoto(invalid))).isInstanceOf(BadRequestException.class);
		assertThatThrownBy(() -> controller.anotherStockPhoto(new UserId(UUID.randomUUID()), id, 1)).isInstanceOf(NotFoundException.class);
		assertThatThrownBy(() -> controller(new BlogPhotos(q -> List.of())).anotherStockPhoto(user, id, 1)).isInstanceOf(BadRequestException.class);
		when(store.find(user, id)).thenReturn(Optional.of(requested));
		assertThatThrownBy(() -> controller.anotherStockPhoto(user, id, 1)).isInstanceOf(ConflictException.class);
		verify(store, never()).save(any(), any());
	}
}
