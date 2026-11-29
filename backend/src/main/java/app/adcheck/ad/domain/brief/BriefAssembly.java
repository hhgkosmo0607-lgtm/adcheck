package app.adcheck.ad.domain.brief;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.ad.domain.CardAdjustment;
import app.adcheck.ad.domain.CardCount;
import app.adcheck.ad.domain.CardFlow;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.MixedFlow;
import app.adcheck.ad.domain.MixedLayout;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.context.AdProduct;
import app.adcheck.ad.domain.context.CreativeMaterials;
import app.adcheck.ad.domain.look.Look;
import app.adcheck.shared.domain.PhotoUse;
import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.error.BadRequestException;

/** 광고 요청을 저장 없이 검사하고 브리프로 조립한다. */
public record BriefAssembly(UUID productId, String text, Goal goal, TemplateType template, String keyFactId,
		String target, String tone, Look look, Genre genre, Integer cardCount, UUID brandId, AdSubject subject) {
	public void requireProduct() {
		if (productId == null) throw new BadRequestException("제품을 고르거나 주제를 적어주세요");
	}

	public void validateSubject() {
		if (brandId == null) throw new BadRequestException("브랜드를 골라주세요");
		subject.validate().ifPresent(message -> { throw new BadRequestException(message); });
	}

	public void validateProductBrand(AdProduct product) {
		if (!product.brandId().equals(brandId)) throw new BadRequestException("이 브랜드의 제품이 아닙니다");
	}

	public String singleProductKey(List<AdFact> facts) {
		return keyFactId != null ? keyFactId : facts.stream().filter(AdFact::hasEvidence).map(AdFact::code).findFirst().orElse(null);
	}

	public void validateCreative(AdContext ctx, LocalDate today) {
		validateTemplate();
		CreativeMaterials.applyLookForNew(ctx, look == null ? Look.NONE : look, subject, today);
	}

	private void validateTemplate() {
		validateTemplate(template, look, subject);
	}

	private static void validateTemplate(TemplateType template, Look look, AdSubject subject) {
		if (look != null && look.extras() != null && (template == null || !template.supportsExtras()))
			throw new BadRequestException("후기·혜택 추가 자료는 혼합형에서 써주세요");
		if (template == null || !template.automaticCount()) return;
		if (look != null && look.creativeChoice() != null)
			throw new BadRequestException(template.label() + " 구성은 예시 선택을 해제하고 골라주세요");
		if (subject != null && !subject.singleProduct())
			throw new BadRequestException(template.label() + " 구성은 제품 하나를 소개할 때만 쓸 수 있어요. 주제 정보글·여러 제품에는 쓸 수 없어요");
	}

	/** 혼합형: 근거 있는 특징·사진·상세 정보로 구성과 장수를 정한다. */
	private static BriefDraft resolveMixed(BriefDraft draft, AdContext ctx) {
		var b = draft.toBuilder();
		// 특징 카드는 저장 순서의 앞 사실을 쓴다: 쓰임이 드러나는 사실을 숫자 사양·소재·색보다 앞에 둔다 (핵심 사실은 MixedLayout이 맨 앞에)
		var facts = ctx.facts().stream().filter(AdFact::hasEvidence).filter(f -> !f.code().startsWith("creative_"))
				.sorted(Comparator.comparing(f -> !f.showsUse())).map(AdFact::code).toList();
		if (facts.isEmpty()) throw new BadRequestException("제품 특징과 근거를 하나 이상 적어주세요");
		boolean scene = ctx.sceneCount() > 0;
		boolean photo = ctx.photoCount() >= MixedFlow.PHOTO_CARD_MIN_PHOTOS;
		ProductSpecs specs = ctx.product() == null ? ProductSpecs.NONE : ctx.product().specs();
		var range = CardCount.forMixedRange(facts.size(), scene, specs.hasLines(), photo, b.look.extras());
		if (b.cardCount == null) b.cardCount = range.max();
		if (!range.contains(b.cardCount)) throw new BadRequestException(range.mixedMessage());
		b.mixedLayout = MixedLayout.resolve(facts, scene, specs, photo, b.look.extras(), b.cardCount);
		return b.build();
	}

	private static int photoCount(AdContext ctx) {
		try { return CardCount.forPhotos(ctx.photoCount()).value(); }
		catch (IllegalArgumentException e) { throw new BadRequestException(e.getMessage()); }
	}

	/** 사진 구성의 입력 조합·장수·옵션을 새 요청과 되묻기 답변에 똑같이 적용한다. */
	public static BriefDraft resolvePhotos(BriefDraft draft, AdContext ctx, LocalDate today) {
        if (draft.template() != null && draft.template().fixedCardFlow()) {
            validateTemplate(draft.template(), draft.look(), draft.subject());
            CreativeMaterials.applyLookForNew(ctx, draft.look(), draft.subject(), today);
            return resolveMixed(draft, ctx);
        }
        if (draft.template() == null || !draft.template().cardsForPhotos()) return limitContent(draft, ctx);
		validateTemplate(draft.template(), draft.look(), draft.subject());
		var b = draft.toBuilder();
		b.cardCount = photoCount(ctx);
		Look l = b.look;
		b.look = new Look(l.color(), l.honorific(), l.emoji(), PhotoUse.ALL, null, l.showPrice(), l.cutout()).withCardStyle(l.cardStyle());
		return b.build();
	}

	private static BriefDraft limitContent(BriefDraft draft, AdContext ctx) {
		if (draft.template() == null || draft.template().automaticCount()
				|| draft.subject() != null && !draft.subject().singleProduct()) return draft;
		int facts = (int) ctx.facts().stream().filter(AdFact::hasEvidence).count();
		var count = CardCount.forProduct(draft.template(), draft.cardCount(), facts, ctx.photoCount());
		var b = draft.toBuilder();
		if (draft.cardCount() != null && count.value() < draft.cardCount()) {
			b.adjustment = new CardAdjustment(draft.cardCount(), facts, count.value());
			b.notes.add(b.adjustment.message());
		}
		b.cardCount = count.value();
		return b.build();
	}

	public String productTarget() { return target == null || target.isBlank() ? null : target.strip(); }
	public String requestText() { return text == null ? "" : text.strip(); }

	/** 제품 브리프의 꾸밈·틀·장수·특징·사진을 한 번에 검사한다. */
	public BriefDraft productDraft(Look remembered, AdProduct product, AdContext ctx, LocalDate today) {
		return productComplete(limitContent(productLayout(productStyle(remembered), product, ctx, today), ctx), ctx);
	}

	/** 브랜드에 기억할 대상·말투·꾸밈. */
	private BriefDraft productStyle(Look remembered) {
		var b = BriefDraft.empty().toBuilder();
		b.target = Brief.requestTarget(target);
		String tone = this.tone() == null || this.tone().isBlank() ? null : this.tone().strip();
		b.tone = tone;
		// 고르지 않은 광고 옵션은 브랜드에 기억된 값으로 (그것도 없으면 렌더러·사진 고르기의 기본값)
		Look picked = this.look() == null ? Look.NONE : this.look();
		b.look = remembered == null ? picked : picked.orOptions(remembered);
		if (!requestText().isEmpty()) b.notes.add(requestText());
		return b.build();
	}

	/** 제품 장르·틀·장수 검사. */
	private BriefDraft productLayout(BriefDraft style, AdProduct product, AdContext ctx, LocalDate today) {
		var b = style.toBuilder();
		b.brandId = product.brandId();
		b.productId = product.id();
		b.goal = this.goal();
		// 장르: 고른 값 → 제품에 기억된 값 → 생활용품·잡화. 장르를 골랐는데 틀을 안 골랐으면 그 장르의 기본 틀
		Genre genre = this.genre() != null ? this.genre() : Genre.stored(product.genre());
		if (!genre.available()) throw new BadRequestException(genre.label() + ": " + genre.notReady());
		b.genre = genre;
		b.cardCount = this.cardCount();
		b.template = this.template() != null ? this.template() : this.genre() != null ? genre.templateFor(subject, b.look.creativeChoice() != null) : null;
		if (b.template != null && b.template.automaticCount()) return resolvePhotos(b.build(), ctx, today);
		if (b.template != null && b.cardCount != null) {
			var range = CardCount.forTemplate(b.template);
			if (!range.contains(b.cardCount)) throw new BadRequestException(range.templateMessage(b.template));
		}
		return b.build();
	}

	/** 강조 특징·예시 사진 검사. */
	private BriefDraft productComplete(BriefDraft layout, AdContext ctx) {
		var b = layout.toBuilder();
		if (this.keyFactId() != null) {
			var fact = ctx.fact(this.keyFactId()).orElseThrow(() -> new BadRequestException("강조할 장점을 다시 골라주세요"));
			b.keyFactId = fact.code();
			b.keyMessage = fact.content();
		}
		requireCreativePhotos(b.look, ctx, b.genre);
		return b.build();
	}

	public BriefDraft subjectDraft(AdContext ctx, LocalDate today) {
		validateTemplate();
		for (int i = 0; i < ctx.products().size(); i++) {
			final String prefix = subject.grouped() || subject.mode() == AdSubject.Mode.TOPIC ? subject.prefix(i) : "";
			if (ctx.facts().stream().noneMatch(f -> f.code().startsWith(prefix) && f.hasEvidence()))
				throw new BadRequestException(ctx.products().get(i).name() + "의 특징과 근거를 하나 이상 적어주세요");
		}
		var b = BriefDraft.empty().toBuilder();
		b.brandId = this.brandId();
		b.subject = subject;
		b.productId = subject.productIds().size() == 1 ? subject.productIds().getFirst() : null;
		b.genre = Genre.orDefault(this.genre());
		if (!b.genre.available()) throw new BadRequestException("아직 지원하지 않는 장르입니다");
		b.goal = this.goal() == null ? (subject.mode() == AdSubject.Mode.TOPIC ? Goal.INTEREST : Goal.PURCHASE) : this.goal();
		b.template = subject.mode() == AdSubject.Mode.TOPIC ? TemplateType.INFO
				: this.template() == null ? b.genre.templateFor(subject, look != null && look.creativeChoice() != null) : this.template();
		var range = CardCount.forSubject(b.template, subject);
		if (b.template.fixedCardFlow()) b.cardCount = this.cardCount();
		else if (b.template.cardsForPhotos()) b.cardCount = photoCount(ctx);
		else if (this.cardCount() != null) b.cardCount = this.cardCount();
		else if (subject.singleProduct()) b.cardCount = CardCount.forProduct(b.template, null,
				(int) ctx.facts().stream().filter(AdFact::hasEvidence).count(), ctx.photoCount()).value();
		else b.cardCount = range.atLeast(CardCount.auto(b.template, ctx.facts().size())).value();
		if (!b.template.fixedCardFlow() && !range.contains(b.cardCount)) throw new BadRequestException(range.subjectMessage());
		b.target = Brief.requestTarget(target);
		b.tone = this.tone();
		Look picked = this.look() == null ? Look.NONE : this.look();
		b.look = ctx.brand().design() == null ? picked : picked.orOptions(ctx.brand().design().options());
		if (subject.mode() == AdSubject.Mode.TOPIC) {
			b.keyFactId = "topic_01";
			b.keyMessage = subject.topic().strip();
		} else {
			var fact = this.keyFactId() == null ? ctx.facts().stream().filter(AdFact::hasEvidence).findFirst().orElseThrow()
					: ctx.fact(this.keyFactId()).orElseThrow(() -> new BadRequestException("강조할 특징을 다시 골라주세요"));
			if (!fact.hasEvidence()) throw new BadRequestException("강조할 특징의 근거를 적어주세요");
			b.keyFactId = fact.code();
			b.keyMessage = fact.content();
		}
		if (!b.template.fixedCardFlow() && this.cardCount() == null && b.look.photoUseOrDefault() == PhotoUse.ALL &&
				(subject.grouped() || subject.mode() == AdSubject.Mode.TOPIC)) {
			int photos = ctx.photoCount();
			b.cardCount = CardCount.toFitSubjectPhotos(b.cardCount, photos).value();
		}
		// 방향의 필수 카드가 들어가지 않으면 저장·작업 등록 전에 거절한다.
		try {
			if (!b.template.fixedCardFlow()) CardFlow.apply(subject.specs(b.template, b.cardCount), b.look.creativeChoice(), subject);
		} catch (IllegalArgumentException e) {
			throw new BadRequestException(e.getMessage());
		}
		String text = requestText();
		// 대상·자료는 사용자가 정한 값 그대로 보존한다. 추가 요청만 참고 사항으로 쓴다.
		if (!text.isEmpty()) b.notes.add(text);
		requireCreativePhotos(b.look, ctx, b.genre);
		return resolvePhotos(b.build(), ctx, today);
	}

	private static void requireCreativePhotos(Look look, AdContext ctx, Genre genre) {
		if (look.creativeChoice() == null) return;
		if (!genre.allowsCreativeChoice()) throw new BadRequestException("앱 광고는 예시 선택을 해제하고 기존 화면 캡처 구성을 사용해주세요");
		look.creativeChoice().photoProblem(
				ctx.photoCount(),
				ctx.sceneCount())
				.ifPresent(message -> { throw new BadRequestException(message); });
	}
}
