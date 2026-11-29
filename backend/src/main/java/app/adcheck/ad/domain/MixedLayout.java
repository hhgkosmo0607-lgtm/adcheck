package app.adcheck.ad.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import app.adcheck.ad.domain.look.AdExtras;
import app.adcheck.shared.domain.ProductSpecs;

/**
 * 혼합형의 특징 수·장면 유무·상세 정보와 빠진 카드 안내. 사용자 참고 사항과 따로 저장한다.
 *
 * @param specs 만들 때의 제품 상세 정보 사본. 상세 카드는 이 값을 그대로 그려서, 나중에 제품을 고쳐도 지난 광고의 고치기·되돌리기가 같은 표를 쓴다.
 *              예전 JSON에는 없어 빈 목록으로 읽는다
 * @param facts 만들 때 근거가 있던 제품 사실 번호 사본. 특징 카드마다 이 중 서로 다른 하나를 코드가 정해 준다.
 *              예전 JSON에는 없어 빈 목록으로 읽고, 그때는 카드별로 정하지 않는다
 */
public record MixedLayout(int features, boolean scene, ProductSpecs specs, List<Omitted> omitted, List<String> facts, Boolean photoCard) {
    public MixedLayout {
        // 사진 카드가 생기기 전 JSON에는 없다
        photoCard = photoCard != null && photoCard;
        if (features < 1 || features > 3) throw new IllegalArgumentException("혼합형 특징은 1~3개입니다");
        specs = ProductSpecs.orNone(specs);
        omitted = omitted == null ? List.of() : List.copyOf(omitted);
        facts = facts == null ? List.of() : List.copyOf(new LinkedHashSet<>(facts));
    }

    /** 사진 카드가 없던 예전 구성 */
    public MixedLayout(int features, boolean scene, ProductSpecs specs, List<Omitted> omitted, List<String> facts) {
        this(features, scene, specs, omitted, facts, Boolean.FALSE);
    }

    public record Omitted(CardRole role, String reason) { }

    /** 상세 카드가 들어가는지 (상세 정보가 한 줄 이상 있을 때) */
    public boolean hasSpecs() {
        return specs.hasLines();
    }

    /**
     * 특징 카드 차례대로 쓸 사실. 핵심 사실을 맨 앞에 두고 나머지는 저장된 순서로, 카드 수만큼 서로 다르게 고른다.
     * 사실 사본이 없는 예전 구성은 빈 목록이다.
     */
    public List<String> featureFacts(String keyFactId, int cards) {
        var ordered = new ArrayList<String>();
        if (facts.contains(keyFactId)) ordered.add(keyFactId);
        facts.stream().filter(id -> !id.equals(keyFactId)).forEach(ordered::add);
        return List.copyOf(ordered.subList(0, Math.min(cards, ordered.size())));
    }

    public static MixedLayout resolve(List<String> facts, boolean scene, ProductSpecs specs, AdExtras extras) {
        return resolve(facts, scene, specs, extras, null);
    }

    /** @param facts 근거 있는 제품 사실 번호 (creative_ 자료 제외) */
    public static MixedLayout resolve(List<String> facts, boolean scene, ProductSpecs specs, AdExtras extras, Integer count) {
        return resolve(facts, scene, specs, false, extras, count);
    }

    /** @param photo 글 없는 사진 카드를 넣을 만큼 사진이 있는지 */
    public static MixedLayout resolve(List<String> facts, boolean scene, ProductSpecs specs, boolean photo, AdExtras extras, Integer count) {
        var omitted = new ArrayList<Omitted>();
        int features = facts.size();
        var remaining = new ArrayList<>(MixedFlow.specs(features, scene, ProductSpecs.orNone(specs).hasLines(), photo, extras, count));
        for (var card : MixedFlow.specs(features, scene, ProductSpecs.orNone(specs).hasLines(), photo, extras, null)) {
            if (!remaining.remove(card)) omitted.add(new Omitted(card.role(), "고른 장수에 맞춰 뺐어요"));
        }
        if (!scene) omitted.add(new Omitted(CardRole.SCENE, "생활 장면 사진이 없어요"));
        if (!ProductSpecs.orNone(specs).hasLines()) omitted.add(new Omitted(CardRole.SPEC, "상세 정보가 없어 상세 카드는 빠져요"));
        if (extras == null || extras.review() == null) omitted.add(new Omitted(CardRole.QUOTE, "후기 자료가 없어요"));
        if (extras == null || extras.offer() == null) omitted.add(new Omitted(CardRole.TERMS, "혜택 자료가 없어 구매 안내를 넣어요"));
        if (!photo) omitted.add(new Omitted(CardRole.PHOTO, "사진이 " + MixedFlow.PHOTO_CARD_MIN_PHOTOS + "장 이상이면 글 없는 사진 카드가 들어가요"));
        return new MixedLayout(Math.max(1, Math.min(3, features)), scene, specs, omitted, facts, photo);
    }
}
