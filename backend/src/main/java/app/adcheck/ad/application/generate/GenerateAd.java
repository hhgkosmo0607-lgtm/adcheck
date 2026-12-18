package app.adcheck.ad.application.generate;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import app.adcheck.ad.application.paint.CardMaker;
import app.adcheck.ad.application.photo.CardImages;
import app.adcheck.ad.application.photo.PhotoPlanner;
import app.adcheck.ad.application.port.AdNotifier;
import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.application.port.AfterGenerate;
import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.application.port.ContentFiles;
import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.ad.application.port.RenderException;
import app.adcheck.ad.application.write.CopyEngine;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.JobStage;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.CreativeMaterials;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.write.EngineFailure;
import app.adcheck.ad.domain.write.EngineResult;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.Clock;
import app.adcheck.shared.application.port.IdGenerator;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobLease;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 광고 제작·저장 뒤 자동 게시를 요청하고 알린다. 작업 JSON은 어댑터가 맡는다. */
public class GenerateAd {
	private final AiUsageStore usage;
	private final UnitOfWork work;
	private final AdRequestStore requests;
	private final ContentStore contents;
	private final CatalogReader catalog;
	private final CopyEngine engine;
	private final CardMaker cardMaker;
	private final ContentFiles storage;
	private final PhotoPlanner photoPlanner;
	private final CardImages images;
	private final AfterGenerate afterGenerate;
	private final AdNotifier notifier;
	private final Clock clock;
	private final IdGenerator ids;

	public GenerateAd(AdRequestStore requests, ContentStore contents, CatalogReader catalog, CopyEngine engine,
			CardMaker cardMaker, ContentFiles storage, PhotoPlanner photoPlanner, CardImages images,
			AfterGenerate afterGenerate, AdNotifier notifier, Clock clock, IdGenerator ids, UnitOfWork work, AiUsageStore usage) {
		this.usage = usage;
		this.work = work;
		this.requests = requests;
		this.contents = contents;
		this.catalog = catalog;
		this.engine = engine;
		this.cardMaker = cardMaker;
		this.storage = storage;
		this.photoPlanner = photoPlanner;
		this.images = images;
		this.afterGenerate = afterGenerate;
		this.notifier = notifier;
		this.clock = clock;
		this.ids = ids;
	}

	public Generated generate(UserId user, UUID requestId, Consumer<JobStage> progress) {
		var request = requests.find(user, requestId)
				.orElseThrow(() -> new InvalidRequest("요청이 없습니다"));
		if (!request.brief().isComplete()) throw new InvalidRequest("브리프가 완성되지 않았습니다");
		Brief brief = request.brief().toBrief();
		// 이 작업이 결과물을 이미 저장했는데(자동 게시까지 걸었을 수 있다) 완료를 적기 전에 멈춰 다시 도는 경우: 새로 만들지 않는다
		var lease = JobLease.current();
		var already = lease.flatMap(l -> contents.madeBy(user, l.jobId()));
		if (already.isPresent()) {
			// 게시는 결과물마다 한 번만 걸린다 (이미 걸렸으면 PublishService가 거절하고 false)
			boolean autoPublished = afterGenerate.afterGenerate(user, request.brandId(), already.get().id());
			return new Generated(already.get().id(), already.get().version(), 0, 0, autoPublished);
		}
		// 사진 종류는 사진 고르기·카드 구성에 쓰인다. 뒤에서 덜 끝난 사진은 여기서 마저 분석한다
		List<UUID> photoProducts = brief.subject() == null ? Collections.singletonList(brief.productId()) : brief.subject().productIds();
		catalog.finishPhotoAnalysis(user, photoProducts);
		// 기다리는 사이 새로 올린 사진은 아직 분석 전이다: 이번 광고에는 쓰지 않는다 (종류를 모른 채 카드에 넣지 않는다)
		AdContext ctx = CreativeMaterials.applyLookForNew(
				catalog.context(user, brief.brandId(), brief.productId(), brief.subject()).onlyFacts(brief.factCodes())
						.withoutAssets(catalog.unanalyzedPhotos(user, photoProducts)), brief.look(), brief.subject(),
				Instant.ofEpochMilli(clock.millis()).atZone(ZoneId.of("Asia/Seoul")).toLocalDate());
		long start = clock.millis();
        ctx = ctx.withMaterials(catalog.advertisingMaterials(user, requestId, ctx));

		EngineResult result;
		try { result = engine.run(brief, ctx, progress); }
		catch (EngineFailure e) {
			usage.record(user, requestId, null, brief.productId(), e.usages(), Outcome.FAILED);
			throw e;
		} catch (AiFailure e) {
			usage.record(user, requestId, null, brief.productId(), e.usages(), Outcome.FAILED);
			throw e;
		}

		List<LlmUsage> usages = new ArrayList<>(result.usages());
		// 코드 정리로 특징 카드를 뺐으면 그 카드를 뺀 규격으로 그린다
		Brief fitted = brief.fitTo(result.copy());
		Generated generated;
		try {
			// 사진 고르기: AI가 올린 사진을 보고 카드마다 어울리는 사진을 고른다
			progress.accept(JobStage.PHOTO);
			List<PhotoPlanner.Photo> photos = images.photos(ctx, brief.template().aiPicksPhotos());
			// 사용량 줄은 고르기가 실패해 종류대로 넣은 경우에도 usages에 남는다
			PhotoPlan photoPlan = photoPlanner.plan(result.copy(), photos, brief.look().photoUseOrDefault(), brief.look().creativeChoice(),
					usages);
			// 누끼는 제품 사진만 (앱·서비스 광고의 사진은 화면 캡처라 배경을 지우지 않는다)
			CardImages.CardPhotos cardPhotos = images.forCards(user, photoPlan, ctx, brief.usesCutout());

			List<byte[]> jpegs;
			CardMaker.Made made;
			try {
				// AI가 카드 디자인을 짜고 그린다 (검사에 걸리면 고쳐서 한 번 더, 그래도 안 되면 기본 틀)
				made = cardMaker.make(images.renderInput(result.copy(), fitted, ctx, cardPhotos, request.id()), fitted, ctx, null, usages,
						progress);
				jpegs = made.jpegs();
			} catch (RenderException e) {
				throw new RenderFailed(e, usages);
			}

			UUID contentId = ids.next();
			List<String> paths = storage.saveCards(user, contentId, jpegs);
			long ms = clock.millis() - start;
			int version = work.locked(user, "content:" + request.id(), () -> {
				int next = contents.nextVersion(user, request.id());
				contents.insert(user, contentId, request.id(), next, result.plan(), result.copy(), paths, usages, ms, photoPlan,
						made.design(), result.notices());
				for (ReviewRound r : result.reviews()) contents.insertReview(user, contentId, r);
				lease.ifPresent(l -> contents.linkJob(user, contentId, l.jobId()));
				return next;
			});
			// 간편 모드: 자동 게시를 켠 계정이고 안전하면 바로 올린다
			boolean autoPublished = afterGenerate.afterGenerate(user, request.brandId(), contentId);
			notifier.adDone(user, request.id(), autoPublished);
			generated = new Generated(contentId, version, result.copyAttempts(), ms, autoPublished);
		} catch (RuntimeException e) {
			usage.record(user, requestId, null, brief.productId(), usages, Outcome.FAILED);
			throw e;
		}
		usage.record(user, requestId, generated.contentId(), brief.productId(), usages, Outcome.SUCCEEDED);
		return generated;
	}

	public record Generated(UUID contentId, int version, int copyAttempts, long durationMs, boolean autoPublished) {}
	public static class InvalidRequest extends RuntimeException {
		public InvalidRequest(String message) {
			super(message);
		}
	}

	public static class RenderFailed extends RuntimeException {
		private final List<LlmUsage> usages;
		public RenderFailed(RenderException cause, List<LlmUsage> usages) {
			super(cause.getMessage(), cause);
			this.usages = List.copyOf(usages);
		}

		public List<LlmUsage> usages() {
			return usages;
		}
	}

	/** 그 작업이 이미 저장한 결과물 (작업 회수 때 실패·환급 전에 본다) */
	public Optional<Content> madeBy(UserId user, UUID jobId) {
		return contents.madeBy(user, jobId);
	}

	public void failed(UserId user, UUID requestId) {
		notifier.adFailed(user, requestId);
	}
}
