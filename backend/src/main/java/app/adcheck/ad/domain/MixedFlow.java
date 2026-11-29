package app.adcheck.ad.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.adcheck.ad.domain.check.CopyRule;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.ad.domain.look.AdExtras;
import app.adcheck.shared.domain.ProductSpecs;
import app.adcheck.shared.domain.error.BadRequestException;

/** 혼합형의 카드 순서와 칸 규격. 구성은 MixedLayout에 따로 저장한다. */
public final class MixedFlow {
    private MixedFlow() { }
    private record Removal(CardRole role, int occurrence) { }
    // 특징 3 → 상세 정보 → 사진 → 특징 2 → 생활 장면 → 후기 순서로 뺀다.
    private static final List<Removal> REMOVAL_ORDER = List.of(
            new Removal(CardRole.BENEFIT, 3), new Removal(CardRole.SPEC, 1), new Removal(CardRole.PHOTO, 1),
            new Removal(CardRole.BENEFIT, 2), new Removal(CardRole.SCENE, 1), new Removal(CardRole.QUOTE, 1));
    /** 글 없는 사진 카드를 넣을 만큼 사진이 있는지 (표지·특징 사진 말고도 남는 사진) */
    public static final int PHOTO_CARD_MIN_PHOTOS = 3;

    /** 근거 있는 특징·사진·상세 정보로 구성과 장수를 정한다. */
    public static BriefDraft resolveLayout(BriefDraft draft, AdContext ctx) {
        var b = draft.toBuilder();
        // 특징 카드는 저장 순서의 앞 사실을 쓴다: 쓰임이 드러나는 사실을 숫자 사양·소재·색보다 앞에 둔다 (핵심 사실은 MixedLayout이 맨 앞에)
        var facts = ctx.facts().stream().filter(AdFact::hasEvidence).filter(f -> !f.code().startsWith("creative_"))
                .sorted(Comparator.comparing(f -> !f.showsUse())).map(AdFact::code).toList();
        if (facts.isEmpty()) throw new BadRequestException("제품 특징과 근거를 하나 이상 적어주세요");
        boolean scene = ctx.sceneCount() > 0;
        boolean photo = ctx.photoCount() >= PHOTO_CARD_MIN_PHOTOS;
        ProductSpecs specs = ctx.product() == null ? ProductSpecs.NONE : ctx.product().specs();
        var range = CardCount.forMixedRange(facts.size(), scene, specs.hasLines(), photo, b.look.extras());
        if (b.cardCount == null) b.cardCount = range.max();
        if (!range.contains(b.cardCount)) throw new BadRequestException(range.mixedMessage());
        b.mixedLayout = MixedLayout.resolve(facts, scene, specs, photo, b.look.extras(), b.cardCount);
        return b.build();
    }

    public static List<CardSpec> specs(int facts, boolean scene, boolean details, AdExtras extras, Integer count) {
        return specs(facts, scene, details, false, extras, count);
    }

    public static List<CardSpec> specs(int facts, boolean scene, boolean details, boolean photo, AdExtras extras, Integer count) {
        var out = new ArrayList<>(specs(facts, scene, details, photo, extras));
        if (count == null) return List.copyOf(out);
        for (var removal : REMOVAL_ORDER) {
            if (out.size() <= count) break;
            int occurrence = 0;
            for (int i = 0; i < out.size(); i++) {
                if (out.get(i).role() == removal.role() && ++occurrence == removal.occurrence()) {
                    out.remove(i);
                    break;
                }
            }
        }
        return List.copyOf(out);
    }

    public static List<CardSpec> specs(int facts, boolean scene, boolean details, AdExtras extras) {
        return specs(facts, scene, details, false, extras);
    }

    /**
     * 룩북·소개·정보·사진 모양을 섞은 순서:
     * 표지 → 특징 1(소개형: 위 사진·아래 글) → 사진(사진형: 글 없음, 사진이 넉넉할 때) → 특징 2(정보형: 사진 없이 글만)
     * → 생활 장면(룩북형: 사진 꽉·띠 위 글) → 특징 3(룩북형: 사진 꽉·띠 위 글) → 상세 정보 → 후기 → 혜택 또는 구매 안내
     */
    public static List<CardSpec> specs(int facts, boolean scene, boolean details, boolean photo, AdExtras extras) {
        int features = Math.max(1, Math.min(3, facts));
        var out = new ArrayList<CardSpec>();
        out.add(spec(CardRole.COVER));
        out.add(spec(CardRole.BENEFIT));
        if (photo) out.add(spec(CardRole.PHOTO));
        if (features >= 2) out.add(INFO_FEATURE);
        if (scene) out.add(spec(CardRole.SCENE));
        if (features >= 3) out.add(spec(CardRole.BENEFIT));
        if (details) out.add(spec(CardRole.SPEC));
        if (extras != null && extras.review() != null) out.add(spec(CardRole.QUOTE));
        out.add(spec(extras != null && extras.offer() != null ? CardRole.TERMS : CardRole.CTA));
        return List.copyOf(out);
    }
    /** 정보형 모양의 특징 카드: 사진 없이 글만 (제목·본문을 크게 가운데) */
    static final CardSpec INFO_FEATURE = CardSpec.of(CardRole.BENEFIT, null, SlotSpec.title(18), SlotSpec.claimBody(70));

    /** 특징 카드가 사진을 꽉 채우고 띠 위에 글을 쓰는지 (세 번째 특징: 룩북형 모양) */
    public static boolean featureBleeds(CardRole role, int ordinal) {
        return role == CardRole.BENEFIT && ordinal >= 3;
    }

    /** 저장된 카드의 규격. 사진 자리가 없는 특징 카드는 정보형 모양(글만) */
    public static CardSpec spec(CardCopy card) {
        return card.role() == CardRole.BENEFIT && card.textOnly() ? INFO_FEATURE : spec(card.role());
    }

    public static CardSpec spec(CardRole role) {
        return switch (role) {
            // 사진형 모양: 글 없이 사진만
            case PHOTO -> CardSpec.of(role, PhotoKind.DETAIL);
            case COVER -> CardSpec.of(role, PhotoKind.PRODUCT, SlotSpec.title(18), SlotSpec.subtitle(28));
            case BENEFIT -> CardSpec.of(role, PhotoKind.DETAIL, SlotSpec.title(18), SlotSpec.claimBody(70));
            case SCENE -> CardSpec.of(role, PhotoKind.SCENE, SlotSpec.title(18), SlotSpec.body(50));
            // 표의 항목·내용은 제품 상세 정보를 그대로 그린다. AI는 제목만 쓴다
            case SPEC -> CardSpec.of(role, PhotoKind.DETAIL, SlotSpec.title(18));
            case QUOTE -> CardSpec.of(role, PhotoKind.SCENE, SlotSpec.title(18), SlotSpec.claimBody(120));
            case TERMS -> CardSpec.of(role, PhotoKind.PRODUCT, SlotSpec.title(18), SlotSpec.claimBody(480));
            default -> CardSpec.of(role, PhotoKind.PRODUCT, SlotSpec.title(18), SlotSpec.body(50));
        };
    }
    /**
     * 특징 카드 번호(1부터) → 그 카드가 쓸 사실 번호. 카드마다 서로 다른 사실을 코드가 정해 AI는 글만 쓴다.
     * 사실 사본이 없는 예전 브리프는 빈 값이다.
     */
    public static Map<Integer, String> featureFacts(Brief brief) {
        var out = new LinkedHashMap<Integer, String>();
        if (!brief.template().mixed() || brief.mixedLayout() == null) return out;
        var cards = planned(brief);
        for (int i = 0; i < cards.size(); i++) if (cards.get(i).fact() != null) out.put(i + 1, cards.get(i).fact());
        return out;
    }

    /** 카드 규격과 특징 카드에 정해 둔 사실. 자동 검사를 끝내 통과하지 못해 뺀 특징 카드는 빠진다. */
    private record Planned(CardSpec spec, String fact) { }

    private static List<Planned> planned(Brief brief) {
        MixedLayout layout = brief.mixedLayout();
        // 예전 JSON에는 구성 필드가 없다. 최소 구성으로 읽고 notes에서 추측하지 않는다.
        var specs = specs(layout == null ? 1 : layout.features(), layout != null && layout.scene(), layout != null && layout.hasSpecs(),
                layout != null && layout.photoCard(), brief.look().extras(), brief.cardCount());
        var facts = layout == null ? List.<String>of()
                : layout.featureFacts(brief.keyFactId(), (int) specs.stream().filter(s -> s.role() == CardRole.BENEFIT).count());
        var out = new ArrayList<Planned>();
        int feature = 0;
        for (var spec : specs) {
            String fact = spec.role() == CardRole.BENEFIT && feature < facts.size() ? facts.get(feature) : null;
            if (spec.role() == CardRole.BENEFIT) feature++;
            if (fact == null || !brief.droppedFacts().contains(fact)) out.add(new Planned(spec, fact));
        }
        return List.copyOf(out);
    }

    /**
     * 특징 카드를 뺄 수 있는지: 사실을 정해 둔 혼합형이고, 핵심 사실 카드가 아니며, 특징 카드가 하나 이상 남는다.
     * 핵심 사실 카드를 빼면 핵심 메시지가 사라진다.
     */
    public static boolean canDrop(Brief brief, int card) {
        var assigned = featureFacts(brief);
        var fact = assigned.get(card);
        return fact != null && !fact.equals(brief.keyFactId()) && assigned.size() > 1;
    }

    /** 특징 카드 하나를 뺀 브리프. */
    public static Brief drop(Brief brief, int card) {
        var dropped = new ArrayList<>(brief.droppedFacts());
        dropped.add(featureFacts(brief).get(card));
        return brief.withDroppedFacts(dropped);
    }

    /**
     * 저장된 문안에 맞춘 브리프. 특징 카드가 정해 둔 수보다 적으면, 문안의 특징 카드가 쓰지 않은 사실의 카드를 뺀 것으로 본다.
     * 쓰지 않은 사실로 맞출 수 없으면 뒤에서부터 뺀다.
     */
    static Brief fit(Brief brief, CopyResult copy) {
        if (!brief.template().mixed() || brief.mixedLayout() == null) return brief;
        var base = brief.withDroppedFacts(List.of());
        var assigned = featureFacts(base);
        int features = (int) copy.cards().stream().filter(c -> c.role() == CardRole.BENEFIT).count();
        int missing = assigned.size() - features;
        if (missing <= 0 || features == 0) return base;
        var used = new HashSet<String>();
        copy.cards().stream().filter(c -> c.role() == CardRole.BENEFIT).forEach(c -> c.slots().forEach(s -> used.addAll(s.factIds())));
        var dropped = assigned.values().stream().filter(id -> !used.contains(id)).toList();
        if (dropped.size() != missing) {
            var all = List.copyOf(assigned.values());
            dropped = all.subList(all.size() - missing, all.size());
        }
        return base.withDroppedFacts(dropped);
    }

    /**
     * 특징 카드 본문이 정해 준 사실을 썼으면 그 카드의 근거 번호를 그 사실 하나로 좁힌다.
     * AI가 핵심 사실이나 비슷한 사실을 덧붙여도 카드 전체가 실패하지 않게 한다. 정해 준 사실을 안 썼으면 그대로 두어 검사가 잡는다.
     */
    public static CopyResult keepFeatureFacts(CopyResult copy, Brief brief) {
        var assigned = featureFacts(brief);
        if (assigned.isEmpty()) return copy;
        var cards = copy.cards().stream().map(card -> {
            var id = assigned.get(card.index());
            var body = card.slot("body");
            return card.role() == CardRole.BENEFIT && id != null && body != null && body.factIds().contains(id)
                    ? card.withOnlyFact(id) : card;
        }).toList();
        return copy.withCards(cards);
    }

    public static List<Problem> validate(CopyResult copy, Brief brief) {
        var assigned = featureFacts(brief);
        if (assigned.isEmpty()) return validate(copy);
        var problems = new ArrayList<Problem>();
        for (var card : copy.cards()) {
            var id = assigned.get(card.index());
            if (card.role() != CardRole.BENEFIT || id == null) continue;
            var ids = new HashSet<String>();
            card.slots().forEach(slot -> ids.addAll(slot.factIds()));
            if (!ids.equals(Set.of(id)))
                problems.add(Problem.format(card.index(), "body", CopyRule.FEATURE_FACT,
                        "이 카드는 " + id + " 사실 하나만 풀어 쓰고 factIds도 [" + id + "]만 써주세요. 다른 카드의 사실은 쓰지 않습니다"));
        }
        return problems;
    }

    /** 카드별로 정해 둔 사실이 없는 예전 브리프: 특징 카드마다 근거 번호가 하나이고 서로 겹치지 않는지 본다. */
    static List<Problem> validate(CopyResult copy) {
        var used = new HashSet<String>();
        var problems = new ArrayList<Problem>();
        for (var card : copy.cards()) {
            if (card.role() != CardRole.BENEFIT) continue;
            var ids = new HashSet<String>();
            card.slots().forEach(slot -> ids.addAll(slot.factIds()));
            if (ids.size() != 1 || ids.stream().anyMatch(id -> id.startsWith("creative_") || used.contains(id)))
                problems.add(Problem.format(card.index(), "body", CopyRule.FEATURE_REPEAT, "특징 카드마다 서로 다른 제품 사실 하나를 써주세요"));
            used.addAll(ids);
        }
        return problems;
    }
    public static List<CardSpec> forBrief(Brief brief) {
        return planned(brief).stream().map(Planned::spec).toList();
    }
}
