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
import app.adcheck.catalog.application.AdMaterialFinder;
import app.adcheck.catalog.application.BrandService;
import app.adcheck.catalog.application.CatalogForAds;
import app.adcheck.catalog.application.FactFinder;
import app.adcheck.catalog.application.PhotoAnalysis;
import app.adcheck.catalog.application.port.*;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.catalog.domain.Brand;
import app.adcheck.catalog.domain.Product;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.shared.domain.JobLease;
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
	final AfterGenerate afterGenerate = mock(AfterGenerate.class);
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

	/**
	 * 사진 분석을 기다리는 사이 새로 올린 사진(아직 분석 전)은 이번 광고에 넣지 않는다.
	 * 전에는 기다림이 끝난 뒤 재료를 다시 읽어, 종류를 모르는 사진이 카드 재료로 들어갔다
	 */
	@Test void photoAddedWhileWaitingIsLeftOut() {
		var generate = generate();
		var analyzed = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.PRODUCT, "a.jpg", "image/jpeg", "a.jpg", null);
		var late = new AdPhoto(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, AdPhoto.Kind.PRODUCT, "b.jpg", "image/jpeg", "b.jpg", null, true);
		var base = Samples.ctx();
		when(catalog.context(eq(user), any(), any(), any()))
				.thenReturn(new AdContext(base.brand(), base.product(), base.facts(), List.of(analyzed, late)));
		when(engine.run(any(), any(), any())).thenThrow(new EngineFailure("멈춤", List.of(), List.of(call), List.of()));
		assertThatThrownBy(() -> generate.generate(user, requestId, s -> {})).isInstanceOf(EngineFailure.class);
		verify(engine).run(any(), argThat(ctx -> ctx.assets().equals(List.of(analyzed))), any());
	}

	/**
	 * 결과물을 저장한 뒤 완료를 적기 전에 멈춰 같은 작업이 다시 돌면, 새로 만들지 않고(AI를 다시 부르지 않고) 그 결과물을 쓴다.
	 * 자동 게시는 결과물마다 한 번만 걸린다 (PublishService가 거절한다)
	 */
	@Test void retriedJobReusesItsContent() throws Exception {
		var generate = generate();
		UUID jobId = UUID.randomUUID();
		var made = mock(app.adcheck.ad.domain.Content.class);
		when(made.id()).thenReturn(contentId);
		when(made.version()).thenReturn(3);
		when(contents.madeBy(user, jobId)).thenReturn(Optional.of(made));
		var result = ScopedValue.where(JobLease.CURRENT, new JobLease(jobId, UUID.randomUUID())).call(() -> generate.generate(user, requestId, s -> {}));
		assertThat(result.contentId()).isEqualTo(contentId);
		assertThat(result.version()).isEqualTo(3);
		verify(engine, never()).run(any(), any(), any());
		verify(afterGenerate).afterGenerate(user, Samples.BRAND_ID, contentId);
	}

	/** 작업 안에서 만든 결과물에는 그 작업 번호를 적는다 (다시 돌 때 찾으려고) */
	@Test void contentIsLinkedToItsJob() throws Exception {
		var generate = generate();
		UUID jobId = UUID.randomUUID();
		when(engine.run(any(), any(), any())).thenReturn(new EngineResult(null, Samples.productIntro(), List.of(), List.of(call), 1));
		when(maker.make(any(), any(), any(), any(), any(), any())).thenReturn(new CardMaker.Made(List.of(), null));
		ScopedValue.where(JobLease.CURRENT, new JobLease(jobId, UUID.randomUUID())).call(() -> generate.generate(user, requestId, s -> {}));
		verify(contents).linkJob(user, contentId, jobId);
	}

	@Test void photoAnalyzedJustAfterReadingMaterialsCannotUseItsDefaultKind() {
		var brands = mock(BrandStore.class);
		var products = mock(ProductStore.class);
		var reader = new CatalogForAds(new BrandService(brands, products), products, brands,
				mock(AdMaterialFinder.class), mock(PhotoAnalysis.class));
		var pending = new Asset(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, Asset.Kind.PRODUCT,
				"late.jpg", "image/jpeg", "late.jpg", null, Asset.AnalysisStatus.PENDING);
		when(products.find(user, Samples.PRODUCT_ID)).thenReturn(Optional.of(
				new Product(Samples.PRODUCT_ID, Samples.BRAND_ID, "텀블러", null, null)));
		when(brands.find(user, Samples.BRAND_ID)).thenReturn(Optional.of(
				new Brand(Samples.BRAND_ID, "온기로", null, null, null, List.of(), null)));
		// 재료를 읽을 때는 분석 전이지만, 다시 조회하면 이미 사용 장면으로 분류됐다
		when(brands.productPhotos(user, Samples.PRODUCT_ID)).thenReturn(List.of(pending))
				.thenReturn(List.of(pending.analyzed(Asset.Kind.SCENE, null)));
		var generate = generate(reader);
		when(engine.run(any(), any(), any())).thenThrow(new EngineFailure("멈춤", List.of(), List.of(call), List.of()));
		assertThatThrownBy(() -> generate.generate(user, requestId, s -> {})).isInstanceOf(EngineFailure.class);
		verify(engine).run(any(), argThat(ctx -> ctx.assets().isEmpty()), any());
	}

	GenerateAd generate() {
		when(catalog.context(eq(user), any(), any(), any())).thenReturn(Samples.ctx());
		return generate(catalog);
	}

	GenerateAd generate(CatalogReader reader) {
		var draft = mock(BriefDraft.class);
		when(draft.isComplete()).thenReturn(true);
		when(draft.toBrief()).thenReturn(Samples.brief(TemplateType.PRODUCT_INTRO));
		when(requests.find(user, requestId)).thenReturn(Optional.of(new AdRequest(requestId, Samples.BRAND_ID, Samples.PRODUCT_ID, "", draft, AdRequest.Phase.SUBMITTED, null)));
		UnitOfWork work = new UnitOfWork() {
			public <T> T locked(UserId u, String scope, Supplier<T> action) { return action.get(); }
		};
		var images = mock(CardImages.class);
		when(images.renderInput(any(), any(), any(), any(), any())).thenCallRealMethod();
		when(images.photos(any())).thenReturn(List.of());
		when(images.forCards(any(), any(), any(), anyBoolean())).thenReturn(new CardImages.CardPhotos(java.util.Map.of(), java.util.Set.of()));
		return new GenerateAd(requests, contents, reader, engine, maker, mock(ContentFiles.class), new PhotoPlanner(mock(PhotoPickerAi.class)), images,
			afterGenerate, mock(AdNotifier.class), () -> 0L, () -> contentId, work, usage);
	}
}
