package app.briefly.ad.application.request;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import app.briefly.ad.application.port.AdRequestStore;
import app.briefly.ad.application.port.BriefReaderAi;
import app.briefly.ad.application.port.CatalogReader;
import app.briefly.ad.application.port.CatalogWriter;
import app.briefly.ad.domain.AdRequest;
import app.briefly.ad.domain.AdSubject;
import app.briefly.ad.domain.BriefDraft;
import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.Goal;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.brief.BriefAssembly;
import app.briefly.ad.domain.brief.BriefResolver;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdProduct;
import app.briefly.ad.domain.look.Look;
import app.briefly.shared.application.port.Clock;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.NotFoundException;

/** 제품·여러 제품·주제로 광고 제작을 요청한다. */
public class CreateAd {
	private final AiUsageStore usage;
	private final AdRequestStore requests;
	private final CatalogReader catalog;
	private final CatalogWriter catalogWriter;
	private final BriefReaderAi normalizer;
	private final SubmitAd submission;
	private final Clock clock;

	public CreateAd(AdRequestStore requests, CatalogReader catalog, CatalogWriter catalogWriter,
			BriefReaderAi normalizer, SubmitAd submission, Clock clock, AiUsageStore usage) {
		this.usage = usage;
		this.requests = requests;
		this.catalog = catalog;
		this.catalogWriter = catalogWriter;
		this.normalizer = normalizer;
		this.submission = submission;
		this.clock = clock;
	}

	public record NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId, String target,
			String tone, Look look, Genre genre, Integer cardCount, UUID brandId, AdSubject subject) {

		public NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId, String target,
				String tone, Look look, Genre genre, Integer cardCount) {
			this(productId, text, goal, template, keyFactId, target, tone, look, genre, cardCount, null, null);
		}

		public NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId, String target,
				String tone, Look look, Genre genre) {
			this(productId, text, goal, template, keyFactId, target, tone, look, genre, null);
		}

		public NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId, String target,
				String tone, Look look) {
			this(productId, text, goal, template, keyFactId, target, tone, look, null, null);
		}

		public NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId, String target) {
			this(productId, text, goal, template, keyFactId, target, null, null, null, null);
		}

		public NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId) {
			this(productId, text, goal, template, keyFactId, null, null, null, null, null);
		}
	}

	public UUID create(UserId user, NewAd in) {
		if (in.subject() != null) return createSubject(user, in);
		var assembly = assembly(in);
		assembly.requireProduct();
		AdProduct product = catalog.findProduct(user, in.productId()).orElseThrow(() -> new NotFoundException("제품"));
		AdContext ctx = catalog.context(user, product.id());
		assembly.validateCreative(ctx, today());
		String target = assembly.productTarget();
		// 기존에는 setTarget 뒤 읽었던 정보다. 저장 없이 사본에 반영해 AI 입력도 유지한다.
		ctx = ctx.withProductTarget(target);
		Look remembered = catalog.findBrand(user, product.brandId())
				.map(br -> br.design() == null ? null : br.design().options()).orElse(null);
		BriefDraft assembled = assembly.productDraft(remembered, product, ctx, today());
		BriefDraft draft = assembled;
		String text = assembly.requestText();
		BriefReaderAi.Read read = null;
		if (!text.isEmpty()) {
			// 고르지 않은 항목만 요청 문장에서 추론하고, 참고 사항(피할 것·분위기)을 뽑는다
			read = normalizer.extract(text, ctx);
			draft = BriefResolver.applyExtraction(draft, read.value(), ctx);
		}
		draft = BriefResolver.resolve(draft, ctx, today());
		if (target != null && !target.equals(product.target())) catalogWriter.setTarget(user, product.id(), target);
		catalogWriter.rememberLook(user, product.brandId(), assembled.tone(), assembled.look());
		if (in.genre() != null && !assembled.genre().name().equals(product.genre()))
			catalogWriter.setGenre(user, product.id(), assembled.genre().name());
		UUID id = requests.insert(user, text, draft, AdRequest.Phase.NEEDS_INPUT);
		if (read != null) usage.record(user, id, null, product.id(), read.usages(), read.succeeded() ? Outcome.SUCCEEDED : Outcome.FAILED);
		catalogWriter.touch(user, product.id());
		catalogWriter.touchBrand(user, product.brandId());
		submission.submitIfComplete(user, id, draft);
		return id;
	}

	private UUID createSubject(UserId user, NewAd in) {
		var subject = in.subject();
		var assembly = assembly(in);
		assembly.validateSubject();
		if (subject.singleProduct()) {
			AdProduct product = catalog.findProduct(user, subject.productIds().getFirst()).orElseThrow(() -> new NotFoundException("제품"));
			// 근거 조회도 기존처럼 직접 고른 특징이 없을 때만 한다.
			assembly.validateProductBrand(product);
			String key = assembly.singleProductKey(in.keyFactId() == null ? catalog.facts(user, product.id()) : List.of());
			return create(user, new NewAd(product.id(), in.text(), in.goal(), in.template(), key,
					in.target(), in.tone(), in.look(), in.genre(), in.cardCount(), null, null));
		}
		AdContext ctx = catalog.context(user, in.brandId(), null, subject);
		assembly.validateCreative(ctx, today());
		BriefDraft assembled = assembly.subjectDraft(ctx, today());
		BriefDraft draft = BriefResolver.resolve(assembled, ctx, today());
		String text = assembly.requestText();
		UUID id = requests.insert(user, text, draft, AdRequest.Phase.NEEDS_INPUT);
		for (var product : ctx.products()) catalogWriter.touch(user, product.id());
		catalogWriter.rememberLook(user, in.brandId(), assembled.tone(), assembled.look());
		catalogWriter.touchBrand(user, in.brandId());
		submission.submitIfComplete(user, id, draft);
		return id;
	}

	private LocalDate today() {
		return Instant.ofEpochMilli(clock.millis()).atZone(ZoneId.of("Asia/Seoul")).toLocalDate();
	}

	private static BriefAssembly assembly(NewAd in) {
		return new BriefAssembly(in.productId(), in.text(), in.goal(), in.template(), in.keyFactId(),
				in.target(), in.tone(), in.look(), in.genre(), in.cardCount(), in.brandId(), in.subject());
	}
}
