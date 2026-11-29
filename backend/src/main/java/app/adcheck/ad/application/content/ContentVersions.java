package app.adcheck.ad.application.content;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.adcheck.ad.application.paint.CardMaker;
import app.adcheck.ad.application.photo.CardImages;
import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.application.port.ContentFiles;
import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.CreativeMaterials;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.application.port.Clock;
import app.adcheck.shared.application.port.IdGenerator;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.error.NotFoundException;

/** 공통 재료 조회와 이미지·검수·새 버전 저장. DB 저장만 짧은 트랜잭션으로 묶는다. */
public class ContentVersions {
	private final AiUsageStore usage;
	private final UnitOfWork work;
	private final ContentStore contents;
	private final AdRequestStore requests;
	private final CatalogReader catalog;
	private final CardMaker cardMaker;
	private final CardImages images;
	private final ContentFiles storage;
	private final Clock clock;
	private final IdGenerator ids;

	public ContentVersions(ContentStore contents, AdRequestStore requests, CatalogReader catalog, CardMaker cardMaker,
			CardImages images, ContentFiles storage, Clock clock, IdGenerator ids, UnitOfWork work, AiUsageStore usage) {
		this.usage = usage;
		this.work = work;
		this.contents = contents;
		this.requests = requests;
		this.catalog = catalog;
		this.cardMaker = cardMaker;
		this.images = images;
		this.storage = storage;
		this.clock = clock;
		this.ids = ids;
	}

	record Source(Brief brief, AdContext ctx) {
	}

	Content find(UserId user, UUID id) {
		return contents.find(user, id).orElseThrow(() -> new NotFoundException("결과물"));
	}

	Source source(UserId user, Content c) {
		var request = requests.find(user, c.requestId()).orElseThrow(() -> new NotFoundException("요청"));
		// 코드 정리로 특징 카드를 뺀 결과물이면 그 카드를 뺀 규격으로 고친다
		Brief brief = request.brief().toBrief().fitTo(c.copy());
		return new Source(brief, CreativeMaterials.applyLook(
				catalog.context(user, brief.brandId(), brief.productId(), brief.subject()).onlyFacts(brief.factCodes()), brief.look(), brief.subject(),
				Instant.ofEpochMilli(clock.millis()).atZone(ZoneId.of("Asia/Seoul")).toLocalDate()));
	}

	Saved save(UserId user, Content prev, Source src, CopyResult copy, List<ReviewRound> reviews,
			List<LlmUsage> aiUsages, Content.Origin origin, String note, PhotoPlan photoPlan) {
		List<LlmUsage> usages = new ArrayList<>(aiUsages);
		Saved saved;
		try { saved = saveVersion(user, prev, src, copy, reviews, usages, origin, note, photoPlan); }
		catch (RuntimeException e) {
			usage.recordEdit(user, prev.requestId(), prev.id(), src.brief().productId(), usages, Outcome.FAILED);
			throw e;
		}
		usage.recordEdit(user, prev.requestId(), saved.contentId(), src.brief().productId(), usages, Outcome.SUCCEEDED);
		return saved;
	}

	void recordFailed(UserId user, Content prev, List<LlmUsage> usages) {
		usage.recordEdit(user, prev.requestId(), prev.id(), null, usages, Outcome.FAILED);
	}

	private Saved saveVersion(UserId user, Content prev, Source src, CopyResult copy, List<ReviewRound> reviews,
			List<LlmUsage> usages, Content.Origin origin, String note, PhotoPlan photoPlan) {
		long start = clock.millis();
		CardImages.CardPhotos photos = images.forCards(user, photoPlan, src.ctx(),
				src.brief().usesCutout());
		// 이전 버전의 디자인을 그대로 써서 모양을 유지한다 (고친 문장이 안 맞으면 그 카드만 고친다)
		CardMaker.Made made = cardMaker.make(
				images.renderInput(copy, src.brief(), src.ctx(), photos, prev.requestId()), src.brief(), src.ctx(), prev.design(), usages);
		List<byte[]> jpegs = made.jpegs();
		UUID id = ids.next();
		List<String> paths = storage.saveCards(user, id, jpegs);
		// 일반 지식 문장을 안 건드렸으면 이전 확인을 이어받는다
		boolean confirmed = !copy.hasGeneralKnowledge()
				|| (prev.knowledgeConfirmed() && prev.copy().knowledge().equals(copy.knowledge()));
		return work.locked(user, "content:" + prev.requestId(), () -> {
			int version = contents.nextVersion(user, prev.requestId());
			contents.insert(user, id, prev.requestId(), version, prev.plan(), copy, paths, usages,
					clock.millis() - start, photoPlan, confirmed, origin, note, made.design(), CopyNotice.carried(prev.notices(), copy));
			for (ReviewRound r : reviews) contents.insertReview(user, id, r);
			return new Saved(id, version);
		});
	}
}
