package app.adcheck.ad.application.request;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.application.port.BriefReaderAi;
import app.adcheck.ad.application.port.CatalogReader;
import app.adcheck.ad.application.port.CatalogWriter;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.brief.BriefAssembly;
import app.adcheck.ad.domain.brief.BriefResolver;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.shared.application.port.Clock;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;
import app.adcheck.shared.domain.error.NotFoundException;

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

	/** @param factCodes 만들기 화면에서 고른 사실 번호. 비었으면 확정 사실을 모두 쓴다 (한 제품 광고만) */
	public record NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId, String target,
			String tone, Look look, Genre genre, Integer cardCount, UUID brandId, AdSubject subject, List<String> factCodes) {

		public NewAd {
			factCodes = factCodes == null ? List.of() : List.copyOf(factCodes);
		}

		public NewAd(UUID productId, String text, Goal goal, TemplateType template, String keyFactId, String target,
				String tone, Look look, Genre genre, Integer cardCount, UUID brandId, AdSubject subject) {
			this(productId, text, goal, template, keyFactId, target, tone, look, genre, cardCount, brandId, subject, null);
		}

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
		AdContext ctx = chosen(catalog.context(user, product.id()), in.factCodes(), in.keyFactId());
		assembly.validateCreative(ctx, today());
		String target = assembly.productTarget();
		// 기존에는 setTarget 뒤 읽었던 정보다. 저장 없이 사본에 반영해 AI 입력도 유지한다.
		ctx = ctx.withProductTarget(target);
		Look remembered = catalog.findBrand(user, product.brandId())
				.map(br -> br.design() == null ? null : br.design().options()).orElse(null);
		BriefDraft assembled = assembly.productDraft(remembered, product, ctx, today());
		if (!in.factCodes().isEmpty()) {
			var withCodes = assembled.toBuilder();
			withCodes.factCodes = in.factCodes();
			assembled = withCodes.build();
		}
		String text = assembly.requestText();
		// AI가 읽어야 완성되는지 알 수 있으므로, 비용이 나가기 전에 크레딧 1개를 잡아 둔다 (마지막 크레딧을 두 요청이 함께 쓰지 못한다).
		// 완성되면 그것으로 등록하고, 아니면(되묻기) 끝에서 놓는다
		UUID hold = text.isEmpty() ? null : submission.hold(user);
		try (var kept = submission.keep(user, hold)) {
			return createProduct(user, in, product, ctx, target, assembled, text, hold);
		} finally {
			submission.release(user, hold);
		}
	}

	private UUID createProduct(UserId user, NewAd in, AdProduct product, AdContext ctx, String target, BriefDraft assembled,
			String text, UUID hold) {
		BriefDraft draft = assembled;
		BriefReaderAi.Read read = null;
		if (!text.isEmpty()) {
			// 고르지 않은 항목만 요청 문장에서 추론하고, 참고 사항(피할 것·분위기)을 뽑는다
			read = normalizer.extract(text, ctx);
			draft = BriefResolver.applyExtraction(draft, read.value(), ctx);
		}
		draft = BriefResolver.resolve(draft, ctx, today());
		if (text.isEmpty() && draft.isComplete()) submission.checkAvailable(user);
		if (target != null && !target.equals(product.target())) catalogWriter.setTarget(user, product.id(), target);
		catalogWriter.rememberLook(user, product.brandId(), assembled.tone(), assembled.look());
		if (in.genre() != null && !assembled.genre().name().equals(product.genre()))
			catalogWriter.setGenre(user, product.id(), assembled.genre().name());
		UUID id = requests.insert(user, text, draft, AdRequest.Phase.NEEDS_INPUT);
		if (read != null) usage.record(user, id, null, product.id(), read.usages(), read.succeeded() ? Outcome.SUCCEEDED : Outcome.FAILED);
		catalogWriter.touch(user, product.id());
		catalogWriter.touchBrand(user, product.brandId());
		submission.submitIfComplete(user, id, draft, hold);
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
					in.target(), in.tone(), in.look(), in.genre(), in.cardCount(), null, null, in.factCodes()));
		}
		AdContext ctx = catalog.context(user, in.brandId(), null, subject);
		assembly.validateCreative(ctx, today());
		BriefDraft assembled = assembly.subjectDraft(ctx, today());
		BriefDraft draft = BriefResolver.resolve(assembled, ctx, today());
		if (draft.isComplete()) submission.checkAvailable(user);
		String text = assembly.requestText();
		UUID id = requests.insert(user, text, draft, AdRequest.Phase.NEEDS_INPUT);
		for (var product : ctx.products()) catalogWriter.touch(user, product.id());
		catalogWriter.rememberLook(user, in.brandId(), assembled.tone(), assembled.look());
		catalogWriter.touchBrand(user, in.brandId());
		submission.submitIfComplete(user, id, draft);
		return id;
	}

	/**
	 * 고른 사실만 남긴다. 확정 사실이 아닌 번호가 있으면 400. 강조할 사실은 고른 것에 없어도 함께 남긴다 (셀러가 직접 고른 사실이다).
	 */
	private static AdContext chosen(AdContext ctx, List<String> codes, String keyFactId) {
		if (codes.isEmpty()) return ctx;
		var known = ctx.facts().stream().map(f -> f.code()).collect(Collectors.toSet());
		if (!known.containsAll(codes)) throw new BadRequestException("고른 사실 중 확정되지 않았거나 없는 것이 있어요. 사실 목록을 다시 확인해 주세요");
		var keep = new ArrayList<>(codes);
		if (keyFactId != null && known.contains(keyFactId) && !keep.contains(keyFactId)) keep.add(keyFactId);
		return ctx.onlyFacts(keep);
	}

	private LocalDate today() {
		return Instant.ofEpochMilli(clock.millis()).atZone(ZoneId.of("Asia/Seoul")).toLocalDate();
	}

	private static BriefAssembly assembly(NewAd in) {
		return new BriefAssembly(in.productId(), in.text(), in.goal(), in.template(), in.keyFactId(),
				in.target(), in.tone(), in.look(), in.genre(), in.cardCount(), in.brandId(), in.subject());
	}
}
