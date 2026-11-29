package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.MixedFlow;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.SlotSpec;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.CopyFallback.Completed;
import app.adcheck.ad.domain.check.CopyFallback.Incomplete;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;

/** 한 번의 완료 작업에서 문제별 수정을 실행한다. 변경 중인 값은 이 실행기 안에만 둔다. */
final class FallbackEdits {
	/** 반복 사이에는 바뀔 수 없는 카피·브리프 사본만 비교한다. */
	record State(CopyResult copy, Brief brief) {}
	State state() { return new State(copy, brief); }
	Completed completed() { return new Completed(copy, brief, notices.forCopy(copy)); }

	private final AdContext ctx;
	private CopyResult copy;
	private Brief brief;
	private final FallbackNotices notices;

	FallbackEdits(CopyResult copy, Brief brief, AdContext ctx, List<CopyNotice> earlier) {
		this.copy = copy;
		this.brief = brief;
		this.ctx = ctx;
		this.notices = new FallbackNotices(earlier);
	}

	/** 뒤 카드부터 고친다. 카드를 빼도 앞 카드 번호는 그대로라 남은 문제가 가리키는 칸이 바뀌지 않는다. */
	void applyAll(List<Problem> problems) {
		var ordered = problems.stream().sorted(Comparator.comparingInt(Problem::card).reversed()).toList();
		int dropped = Integer.MAX_VALUE;
		for (var p : ordered) {
			// 뺀 카드의 다른 문제는 건너뛴다
			if (p.card() >= dropped || p.card() > copy.cards().size()) continue;
			int before = copy.cards().size();
			apply(p);
			if (copy.cards().size() < before) dropped = p.card();
		}
	}

	private void apply(Problem p) {
		var policy = Fallback.of(p);
		switch (policy) {
			case TRIM -> trim(p);
			case DEFAULT_TEXT -> fillDefault(p);
			case REMOVE_SLOT -> updateCard(p.card(), card -> new CardCopy(card.index(), card.role(), card.photoKind(),
					card.slots().stream().filter(s -> !s.name().equals(p.slot())).toList()));
			case CLEAN_FACTS -> cleanFacts(p);
			case FACT_TEXT -> factText(p.card(), p.slot() == null ? "body" : p.slot(), p.suggestion(), false);
			case KEY_FACT -> keyFact();
			case FIX_ROLE -> fixRole(p.card());
			case FEATURE_CARD -> feature(p.card());
			case ADD_REQUIRED -> addRequired(p);
			case REMOVE_EXPRESSION -> removeExpression(p);
			case GIVE_UP_LAYOUT, GIVE_UP_ANSWER -> throw new Incomplete(policy.failure());
		}
	}

	// ---- 정책별 고치기

	private void trim(Problem p) {
		if (p.card() > 0) {
			var ss = spec(p.card()).slot(p.slot());
			var text = copy.cards().get(p.card() - 1).text(p.slot());
			if (ss == null || text == null) return;
			setText(p.card(), p.slot(), CopyFallback.shorten(text, ss.maxLength()));
		} else if ("hashtags".equals(p.slot())) {
			copy = copy.withHashtags(copy.hashtags().stream().limit(TemplateType.HASHTAG_MAX).toList());
		} else {
			copy = copy.withCaption(CopyFallback.shorten(copy.caption(), TemplateType.CAPTION_MAX));
		}
		note(CopyNotice.Kind.FIXED, p.card(), p.slot(), "글이 길어 칸에 맞게 줄였어요");
	}

	private void fillDefault(Problem p) {
		if (p.card() == 0) {
			copy = copy.withCaption(defaultCaption());
			note(CopyNotice.Kind.FIXED, 0, "caption", "비어 있던 캡션을 기본 문구로 채웠어요");
			return;
		}
		var ss = spec(p.card()).slot(p.slot());
		if (ss == null) return;
		if (ss.claim()) {
			factText(p.card(), p.slot(), null, false);
			return;
		}
		setSlot(p.card(), new SlotCopy(p.slot(), defaultText(spec(p.card()), ss), List.of(), false));
		note(CopyNotice.Kind.FIXED, p.card(), p.slot(), "비어 있던 칸을 기본 문구로 채웠어요");
	}

	/** 쓸 수 없는 사실 번호를 지운다. 장점 문장이 근거를 잃으면 근거 있는 사실 문장으로 바꾼다. */
	private void cleanFacts(Problem p) {
		var card = copy.cards().get(p.card() - 1);
		var spec = spec(p.card());
		var slot = card.slot(p.slot());
		var ss = spec.slot(p.slot());
		if (slot == null || ss == null) return;
		var kept = slot.factIds().stream().filter(id -> new FallbackFacts(copy, brief, ctx).allowed(id, p.card(), ss.claim())).toList();
		boolean knowledge = slot.generalKnowledge() && spec.allowGeneralKnowledge();
		boolean lostBasis = kept.size() < slot.factIds().size() || slot.generalKnowledge() && !knowledge;
		if (ss.claim() && lostBasis) {
			factText(p.card(), p.slot(), kept.isEmpty() ? null : kept.getFirst(), false);
			return;
		}
		setSlot(p.card(), new SlotCopy(slot.name(), slot.text(), kept, knowledge));
	}

	/**
	 * 칸을 근거 있는 사실 문장 그대로 바꾼다. 사실 원문은 사용자가 근거와 함께 등록한 것이라 검사를 통과한다.
	 *
	 * @param fresh 다른 카드가 쓰지 않은 사실만 고른다 (특징 반복)
	 */
	private void factText(int card, String slot, String preferred, boolean fresh) {
		var ss = spec(card).slot(slot);
		if (ss == null) return;
		String id = new FallbackFacts(copy, brief, ctx).choose(card, preferred, fresh);
		if (id == null) throw new Incomplete(Fallback.TOO_FEW_FACTS);
		var fact = ctx.fact(id).orElseThrow();
		setSlot(card, new SlotCopy(slot, CopyFallback.shorten(fact.content(), ss.maxLength()), List.of(id), false));
		note(CopyNotice.Kind.FIXED, card, slot, "검사를 통과하지 못한 문장을 제품 정보 그대로의 문장으로 바꿨어요");
	}

	private void keyFact() {
		String key = brief.keyFactId();
		var specs = brief.specs();
		int target = new MixedFlow(brief).featureFacts().entrySet().stream().filter(e -> e.getValue().equals(key))
				.map(Map.Entry::getKey).findFirst().orElse(0);
		for (int n = 1; target == 0 && n <= specs.size(); n++)
			if (specs.get(n - 1).role() == CardRole.BENEFIT && claimBody(specs.get(n - 1))) target = n;
		for (int n = 1; target == 0 && n <= specs.size(); n++)
			if (claimBody(specs.get(n - 1))) target = n;
		if (target > 0) {
			factText(target, "body", key, false);
		} else if (specs.getFirst().slot("subtitle") != null && ctx.fact(key).isPresent()) {
			var max = specs.getFirst().slot("subtitle").maxLength();
			setSlot(1, new SlotCopy("subtitle", CopyFallback.shorten(ctx.fact(key).get().content(), max), List.of(key), false));
		} else {
			throw new Incomplete(Fallback.GENERIC);
		}
		note(CopyNotice.Kind.FIXED, target > 0 ? target : 1, target > 0 ? "body" : "subtitle", "핵심 메시지가 빠져 있어 넣었어요");
	}

	private void fixRole(int n) {
		var spec = spec(n);
		updateCard(n, card -> new CardCopy(n, spec.role(), spec.photoKind(),
				card.slots().stream().filter(s -> spec.slot(s.name()) != null).toList()));
	}

	/** 혼합형 특징 카드는 빼고, 뺄 수 없으면 정해 둔 사실(없으면 다른 카드가 쓰지 않은 사실) 문장으로 바꾼다. */
	private void feature(int n) {
		if (new MixedFlow(brief).canDrop(n)) {
			drop(n);
			return;
		}
		String assigned = new MixedFlow(brief).featureFacts().get(n);
		updateCard(n, card -> new CardCopy(card.index(), card.role(), card.photoKind(), card.slots().stream()
				.map(s -> new SlotCopy(s.name(), s.text(), List.of(), false)).toList()));
		factText(n, "body", assigned, assigned == null);
	}

	private void drop(int n) {
		String fact = new MixedFlow(brief).featureFacts().get(n);
		brief = new MixedFlow(brief).drop(n);
		var cards = new ArrayList<CardCopy>();
		for (var card : copy.cards()) {
			if (card.index() == n) continue;
			cards.add(new CardCopy(cards.size() + 1, card.role(), card.photoKind(), card.slots()));
		}
		copy = copy.withCards(cards);
		String name = ctx.fact(fact).map(AdFact::content).orElse(fact);
		notices.drop(n, fact, name);
	}

	private void addRequired(Problem p) {
		String required = p.suggestion();
		if (p.card() == 0) {
			String base = copy.caption() == null ? "" : copy.caption().strip();
			int room = TemplateType.CAPTION_MAX - CopyValidator.length(required) - 1;
			copy = copy.withCaption((base.isEmpty() ? "" : CopyFallback.shorten(base, Math.max(0, room)) + "\n") + required);
			note(CopyNotice.Kind.FIXED, 0, "caption", "꼭 표시해야 할 문구를 캡션에 넣었어요");
			return;
		}
		var ss = spec(p.card()).slot(p.slot());
		var text = copy.cards().get(p.card() - 1).text(p.slot());
		if (ss == null) return;
		String joined = text == null || text.isBlank() ? required : text.strip() + " " + required;
		setText(p.card(), p.slot(), CopyValidator.length(joined) <= ss.maxLength() ? joined : required);
		note(CopyNotice.Kind.FIXED, p.card(), p.slot(), "꼭 표시해야 할 문구를 넣었어요");
	}

	/** 법규 검수에 걸린 문장만 빼고, 남는 글이 없으면 안전한 문장으로 바꾼다. 결과 화면에 확인이 필요한 곳으로 남긴다. */
	private void removeExpression(Problem p) {
		String message = "검수에 걸린 표현(" + p.ruleLabel() + ")을 빼거나 바꿨어요. 게시 전에 확인해 주세요";
		if (p.card() == 0 && "hashtags".equals(p.slot())) {
			copy = copy.withHashtags(copy.hashtags().stream().filter(tag -> !FallbackExpressions.mentions(tag, p.text()) && new FallbackExpressions(copy, brief, ctx).clean(tag, 0, "hashtags", List.of())).toList());
			note(CopyNotice.Kind.CHECK, 0, "hashtags", message);
			return;
		}
		if (p.card() == 0) {
			String kept = new FallbackExpressions(copy, brief, ctx).withoutFlagged(copy.caption(), p.text(), 0, "caption", List.of());
			copy = copy.withCaption(kept.isBlank() ? defaultCaption() : kept);
			note(CopyNotice.Kind.CHECK, 0, "caption", message);
			return;
		}
		if (p.card() > copy.cards().size()) return;
		var card = copy.cards().get(p.card() - 1);
		String slotName = p.slot() != null ? p.slot() : card.slots().stream()
				.filter(s -> p.text() != null && FallbackExpressions.mentions(s.text(), p.text())).map(SlotCopy::name).findFirst()
				.orElse(card.slot("body") != null ? "body" : "title");
		var slot = card.slot(slotName);
		var ss = spec(p.card()).slot(slotName);
		if (slot == null || ss == null) return;
		String kept = new FallbackExpressions(copy, brief, ctx).withoutFlagged(slot.text(), p.text(), p.card(), slotName, slot.factIds());
		if (!kept.isBlank()) setText(p.card(), slotName, kept);
		else if (ss.claim()) factText(p.card(), slotName, null, false);
		else setSlot(p.card(), new SlotCopy(slotName, defaultText(spec(p.card()), ss), List.of(), false));
		note(CopyNotice.Kind.CHECK, p.card(), slotName, message);
	}

	// ---- 문장 다루기

	private String defaultText(CardSpec spec, SlotSpec ss) {
		String text;
		if (ss.name().equals("title")) text = name();
		else if (spec.role() == CardRole.CTA) text = "프로필 링크에서 자세히 확인해 보세요";
		else text = brief.keyMessage() == null || brief.keyMessage().isBlank() ? name() : brief.keyMessage();
		return CopyFallback.shorten(text, ss.maxLength());
	}

	private String defaultCaption() {
		String key = brief.keyMessage() == null ? "" : brief.keyMessage().strip();
		return CopyFallback.shorten(key.isEmpty() ? name() : name() + "\n" + key, TemplateType.CAPTION_MAX);
	}

	private String name() {
		if (ctx.product() != null && ctx.product().name() != null && !ctx.product().name().isBlank()) return ctx.product().name();
		return ctx.brand().name() == null ? "" : ctx.brand().name();
	}

	// ---- 사실 고르기

	// ---- 값 바꾸기

	private CardSpec spec(int card) {
		return brief.specs().get(card - 1);
	}

	private static boolean claimBody(CardSpec spec) {
		return spec.slot("body") != null && spec.slot("body").claim();
	}

	private void setText(int card, String slot, String text) {
		updateCard(card, c -> c.withSlotText(slot, text));
	}

	/** 칸을 바꾸고, 그 칸이 없으면 더한다. */
	private void setSlot(int card, SlotCopy slot) {
		updateCard(card, c -> c.slot(slot.name()) != null ? c.withSlot(slot) : new CardCopy(c.index(), c.role(), c.photoKind(),
				Stream.concat(c.slots().stream(), Stream.of(slot)).toList()));
	}

	private void updateCard(int card, UnaryOperator<CardCopy> change) {
		var cards = new ArrayList<>(copy.cards());
		cards.set(card - 1, change.apply(cards.get(card - 1)));
		copy = copy.withCards(cards);
	}

	private void note(CopyNotice.Kind kind, int card, String slot, String message) {
		notices.add(kind, card, slot, message);
	}

}
