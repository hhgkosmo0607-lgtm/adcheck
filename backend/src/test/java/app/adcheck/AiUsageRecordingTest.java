package app.adcheck;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.application.generate.GenerateAd;
import app.adcheck.ad.application.paint.CardMaker;
import app.adcheck.ad.application.photo.CardImages;
import app.adcheck.ad.application.photo.PhotoPlanner;
import app.adcheck.ad.application.port.*;
import app.adcheck.ad.application.request.CreateAd;
import app.adcheck.ad.application.request.SubmitAd;
import app.adcheck.ad.application.write.CopyEngine;
import app.adcheck.ad.domain.*;
import app.adcheck.ad.domain.brief.BriefExtraction;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.ad.domain.write.EngineFailure;
import app.adcheck.ad.domain.write.EngineResult;
import app.adcheck.catalog.application.FactFinder;
import app.adcheck.catalog.application.port.*;
import app.adcheck.catalog.domain.Product;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.Samples;

/** 기록을 받는 유스케이스에서 성공·실패를 한 번만 기록하는지 확인한다. */
class AiUsageRecordingTest {
	final UserId user = new UserId(UUID.randomUUID());
	final UUID requestId = UUID.randomUUID(), contentId = UUID.randomUUID();
	final AiUsageStore usage = mock(AiUsageStore.class);
	final CatalogReader catalog = mock(CatalogReader.class);
	final AdRequestStore requests = mock(AdRequestStore.class);
	final CopyEngine engine = mock(CopyEngine.class);
	final CardMaker maker = mock(CardMaker.class);
	final ContentStore contents = mock(ContentStore.class);
	final LlmUsage call = new LlmUsage(Stage.COPY, "test", 10, 5, 2, BigDecimal.ZERO, 3);

	@Test void briefSuccess() { brief(true); }
	@Test void briefParseFailureStillRecords() { brief(false); }

	void brief(boolean succeeded) {
		var ai = mock(BriefReaderAi.class);
		when(ai.extract(anyString(), any())).thenReturn(new BriefReaderAi.Read(BriefExtraction.none(), List.of(call), succeeded));
		when(catalog.findProduct(user, Samples.PRODUCT_ID)).thenReturn(Optional.of(Samples.product()));
		when(catalog.context(user, Samples.PRODUCT_ID)).thenReturn(Samples.ctx());
		when(catalog.findBrand(user, Samples.BRAND_ID)).thenReturn(Optional.of(Samples.brand()));
		when(requests.insert(eq(user), anyString(), any(), any())).thenReturn(requestId);
		var create = new CreateAd(requests, catalog, mock(CatalogWriter.class), ai, mock(SubmitAd.class), () -> 0, usage);
		create.create(user, new CreateAd.NewAd(Samples.PRODUCT_ID, "광고", null, null, null));
		verify(usage).record(user, requestId, null, Samples.PRODUCT_ID, List.of(call), succeeded ? Outcome.SUCCEEDED : Outcome.FAILED);
		verifyNoMoreInteractions(usage);
	}

	@Test void generationSuccessOnce() {
		var generate = generate();
		when(engine.run(any(), any(), any())).thenReturn(new EngineResult(null, Samples.productIntro(), List.of(), List.of(call), 1));
		when(maker.make(any(), any(), any(), any(), any(), any())).thenReturn(new CardMaker.Made(List.of(), null));
		generate.generate(user, requestId, s -> {});
		verify(usage).record(user, requestId, contentId, Samples.PRODUCT_ID, List.of(call), Outcome.SUCCEEDED);
		verifyNoMoreInteractions(usage);
	}

	@Test void engineFailureOnce() {
		var generate = generate();
		when(engine.run(any(), any(), any())).thenThrow(new EngineFailure("실패", List.of(), List.of(call), List.of()));
		assertThatThrownBy(() -> generate.generate(user, requestId, s -> {})).isInstanceOf(EngineFailure.class);
		verify(usage).record(user, requestId, null, Samples.PRODUCT_ID, List.of(call), Outcome.FAILED);
		verifyNoMoreInteractions(usage);
	}

	@Test void renderFailureIncludesDesignCall() {
		var generate = generate();
		var design = new LlmUsage(Stage.DESIGN, "test", 1, 1, BigDecimal.ZERO, 1);
		when(engine.run(any(), any(), any())).thenReturn(new EngineResult(null, Samples.productIntro(), List.of(), List.of(call), 1));
		when(maker.make(any(), any(), any(), any(), any(), any())).thenAnswer(i -> {
			List<LlmUsage> calls = i.getArgument(4);
			calls.add(design);
			throw new RenderException("렌더 실패");
		});
		assertThatThrownBy(() -> generate.generate(user, requestId, s -> {})).isInstanceOf(GenerateAd.RenderFailed.class)
			.satisfies(e -> assertThat(((GenerateAd.RenderFailed) e).usages()).containsExactly(call, design));
		verify(usage).record(user, requestId, null, Samples.PRODUCT_ID, List.of(call, design), Outcome.FAILED);
		verifyNoMoreInteractions(usage);
	}

	@Test void factsSuccessOnce() { facts(false); }
	@Test void factsParseFailureOnce() { facts(true); }

	void facts(boolean failed) {
		var products = mock(ProductStore.class);
		var photos = mock(PhotoReader.class);
		var page = mock(SalesPageReader.class);
		var ai = mock(FactSuggesterAi.class);
		when(products.find(user, Samples.PRODUCT_ID)).thenReturn(Optional.of(new Product(Samples.PRODUCT_ID, Samples.BRAND_ID, "제품", "가격", null)));
		when(catalog.context(user, Samples.PRODUCT_ID)).thenReturn(Samples.ctx());
		when(photos.photos(any())).thenReturn(List.of());
		when(page.read(null)).thenReturn(new SalesPageReader.Result("페이지", null));
		if (failed) when(ai.suggest(any(), any(), any())).thenThrow(new FactSuggesterAi.Failed(new RuntimeException("잘못된 답"), List.of(call)));
		else when(ai.suggest(any(), any(), any())).thenReturn(new FactSuggesterAi.Suggested(List.of(), List.of(call)));
		new FactFinder(products, catalog, photos, page, ai, usage).find(user, Samples.PRODUCT_ID);
		verify(usage).record(user, null, null, Samples.PRODUCT_ID, List.of(call), failed ? Outcome.FAILED : Outcome.SUCCEEDED);
		verifyNoMoreInteractions(usage);
	}

	GenerateAd generate() {
		var draft = mock(BriefDraft.class);
		when(draft.isComplete()).thenReturn(true);
		when(draft.toBrief()).thenReturn(Samples.brief(TemplateType.PRODUCT_INTRO));
		when(requests.find(user, requestId)).thenReturn(Optional.of(new AdRequest(requestId, Samples.BRAND_ID, Samples.PRODUCT_ID, "", draft, AdRequest.Phase.SUBMITTED, null)));
		when(catalog.context(eq(user), any(), any(), any())).thenReturn(Samples.ctx());
		UnitOfWork work = new UnitOfWork() {
			public <T> T locked(UserId u, String scope, Supplier<T> action) { return action.get(); }
		};
		var images = mock(CardImages.class);
		when(images.renderInput(any(), any(), any(), any(), any())).thenCallRealMethod();
		when(images.photos(any())).thenReturn(List.of());
		when(images.forCards(any(), any(), any(), anyBoolean())).thenReturn(new CardImages.CardPhotos(java.util.Map.of(), java.util.Set.of()));
		return new GenerateAd(requests, contents, catalog, engine, maker, mock(ContentFiles.class), new PhotoPlanner(mock(PhotoPickerAi.class)), images,
			mock(AfterGenerate.class), mock(AdNotifier.class), () -> 0L, () -> contentId, work, usage);
	}
}
