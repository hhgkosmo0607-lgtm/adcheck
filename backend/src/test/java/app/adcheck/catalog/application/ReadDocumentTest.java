package app.adcheck.catalog.application;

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
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import app.adcheck.catalog.application.port.BrandStore;
import app.adcheck.catalog.application.port.DocumentFactAi;
import app.adcheck.catalog.application.port.DocumentFiles;
import app.adcheck.catalog.application.port.DocumentReader;
import app.adcheck.catalog.application.port.DocumentStore;
import app.adcheck.catalog.application.port.ImageTextAi;
import app.adcheck.catalog.application.port.ProductStore;
import app.adcheck.catalog.domain.Brand;
import app.adcheck.catalog.domain.DocumentFacts;
import app.adcheck.catalog.domain.Product;
import app.adcheck.catalog.domain.ProductDocument;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.JobLeaseLost;
import app.adcheck.shared.domain.UserId;

class ReadDocumentTest {
	private final UserId user = new UserId(UUID.randomUUID());
	private final UUID brand = UUID.randomUUID();
	private final DocumentStore documents = mock(DocumentStore.class);
	private final BrandStore brands = mock(BrandStore.class);
	private final ProductStore products = mock(ProductStore.class);
	private final DocumentFactAi ai = mock(DocumentFactAi.class);
	private boolean reclaimed;
	private final UnitOfWork work = new UnitOfWork() {
		public <T> T locked(UserId owner, String scope, Supplier<T> action) {
			if (reclaimed) throw new JobLeaseLost(JobLease.current().orElseThrow());
			return action.get();
		}
	};
	private final DocumentReader reader = (name, bytes) -> new DocumentReader.Text(
			List.of(new DocumentFacts.Page("본문", "컵 가격 1000원, 접시 가격 2000원")), 1);
	private final ReadDocument read = new ReadDocument(documents, brands, products, mock(DocumentFiles.class), reader,
			ai, mock(ImageTextAi.class), mock(AiUsageStore.class), work);

	private ProductDocument document() {
		var doc = ProductDocument.uploaded(UUID.randomUUID(), brand, null, "가격표.txt", "file", "text/plain");
		when(documents.find(user, doc.id())).thenReturn(Optional.of(doc));
		when(brands.find(user, brand)).thenReturn(Optional.of(new Brand(brand, "그릇", null, null, null, List.of(), null)));
		return doc;
	}

	@ParameterizedTest
	@EnumSource(ProductDocument.Stage.class)
	void reclaimedJobCannotWriteStage(ProductDocument.Stage stage) {
		var doc = document();
		reclaimed = stage == ProductDocument.Stage.READ;
		when(ai.sort(any(), any(), any(), any())).thenReturn(new DocumentFactAi.Sorted(List.of(), List.of()));
		var lease = new JobLease(UUID.randomUUID(), UUID.randomUUID());
		assertThatThrownBy(() -> ScopedValue.where(JobLease.CURRENT, lease)
				.call(() -> read.read(user, doc.id(), saved -> reclaimed = true))).isInstanceOf(JobLeaseLost.class);
		verify(documents, never()).save(user, doc.running(stage));
		if (stage == ProductDocument.Stage.EXTRACT) verify(documents).save(user, doc.running(ProductDocument.Stage.READ));
	}

	@Test
	void oppositeDocumentOrdersUpdateProductsInTheSameOrder() {
		var cup = new Product(new UUID(0, 1), brand, "컵", null, null);
		var plate = new Product(new UUID(0, 2), brand, "접시", null, null);
		when(products.list(user, brand)).thenReturn(List.of(plate, cup));
		var a = new DocumentFactAi.Placed("컵", new DocumentFacts.Proposal("가격 1000원", "컵 가격 1000원", "본문"));
		var b = new DocumentFactAi.Placed("접시", new DocumentFacts.Proposal("가격 2000원", "접시 가격 2000원", "본문"));
		when(ai.sort(any(), any(), any(), any())).thenReturn(new DocumentFactAi.Sorted(List.of(b, a), List.of()))
				.thenReturn(new DocumentFactAi.Sorted(List.of(a, b), List.of()));
		read.read(user, document().id(), stage -> {});
		read.read(user, document().id(), stage -> {});
		var ids = ArgumentCaptor.forClass(UUID.class);
		verify(products, org.mockito.Mockito.times(4)).update(eq(user), ids.capture(), any(), any(), any(), any());
		assertThat(ids.getAllValues()).containsExactly(cup.id(), plate.id(), cup.id(), plate.id());
	}
}
