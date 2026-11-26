package app.briefly.ad.domain.photo;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardSpec;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.look.CreativeChoice;

/** 선택한 사진을 대표 사진·구성·전부 쓰기 조건에 맞춘다. */
final class PhotoAdjustment {
	private PhotoAdjustment() {}

	/**
	 * 맨 앞 사진이 대표(사용자 결정 10/21): 표지 카드에 사진이 들어가는 구성이면 맨 앞 사진을 표지에 둔다.
	 * AI가 그 사진을 다른 카드에 골랐으면 표지에 있던 사진과 자리를 바꾸고, 쓸 수 없다고 뺐어도 표지에는 쓴다.
	 * 여러 제품 광고는 제품별 배분(balance)이 정하므로 그대로 둔다.
	 */
	public static PhotoPlan withCover(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		plan = fillContent(plan, copy, photos);
		if (!PhotoRules.fixesCover(copy, choice)) return plan;
		var cover = photos.stream().filter(p -> p.kind() != AdPhoto.Kind.LOGO).findFirst().orElse(null);
		int coverCard = copy.cards().getFirst().index();
		if (cover == null || cover.id().equals(plan.cards().get(coverCard))) return plan;
		Map<Integer, UUID> cards = new TreeMap<>(plan.cards());
		UUID old = cards.put(coverCard, cover.id());
		cards.entrySet().stream().filter(e -> e.getKey() != coverCard && e.getValue().equals(cover.id())).map(Map.Entry::getKey)
				.findFirst().ifPresent(card -> {
					if (old == null) cards.remove(card);
					else cards.put(card, old);
				});
		var excluded = plan.excluded().stream().filter(e -> !cover.id().equals(e.photoId())).toList();
		return fillContent(new PhotoPlan(new LinkedHashMap<>(cards), excluded, plan.byAi(), plan.usage()), copy, photos);
	}

	private static PhotoPlan fillContent(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos) {
		if (!copy.template().fillsContentPhotos() || copy.subject() != null && !copy.subject().singleProduct()) return plan;
		var eligible = photos.stream().filter(p -> p.kind() != AdPhoto.Kind.LOGO)
				.filter(p -> plan.excluded().stream().noneMatch(e -> e.photoId().equals(p.id()))).toList();
		var pool = eligible.isEmpty() ? photos.stream().filter(p -> p.kind() != AdPhoto.Kind.LOGO).limit(1).toList() : eligible;
		if (pool.isEmpty()) return plan;
		var cards = new LinkedHashMap<>(plan.cards());
		for (var card : copy.cards()) {
			if (!card.role().needsContentFact() || cards.containsKey(card.index())) continue;
			var next = pool.stream().min(Comparator.comparingLong(p -> cards.values().stream().filter(p.id()::equals).count())).orElseThrow();
			cards.put(card.index(), next.id());
		}
		return new PhotoPlan(cards, plan.excluded(), plan.byAi(), plan.usage());
	}

	/**
	 * 혼합형 규칙으로 고친다: 한 사진은 한 카드에만, 장면 카드는 사용 장면(SCENE) 사진만.
	 * 장면 카드가 비면 아직 안 쓴 사용 장면 사진을 넣는다 (장면 카드는 사용 장면 사진이 있을 때만 생긴다). AI가 뺀 사진은 뒤로 미룬다.
	 */
	public static PhotoPlan fitMixed(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos) {
		if (!copy.template().requiresRolePhotos()) return plan;
		Map<UUID, AdPhoto> byId = new HashMap<>();
		photos.forEach(p -> byId.put(p.id(), p));
		Map<Integer, UUID> cards = new TreeMap<>();
		for (var e : new TreeMap<>(plan.cards()).entrySet()) {
			AdPhoto p = byId.get(e.getValue());
			boolean scene = copy.cards().get(e.getKey() - 1).role().scenePhotoOnly();
			// 글만 쓰는 카드(정보형 모양 특징)에는 사진을 넣지 않는다
			boolean textOnly = e.getKey() - 1 < copy.specs().size() && copy.specs().get(e.getKey() - 1).textOnly();
			if (p == null || textOnly || cards.containsValue(p.id()) || scene && p.kind() != AdPhoto.Kind.SCENE) continue;
			cards.put(e.getKey(), p.id());
		}
		for (var card : copy.cards()) {
			if (!card.role().scenePhotoOnly() || cards.containsKey(card.index())) continue;
			var rejected = plan.excluded().stream().map(PhotoPlan.Excluded::photoId).collect(java.util.stream.Collectors.toSet());
			photos.stream().filter(p -> p.kind() == AdPhoto.Kind.SCENE && !cards.containsValue(p.id()))
					.min(Comparator.comparingInt(p -> rejected.contains(p.id()) ? 1 : 0))
					.ifPresent(p -> cards.put(card.index(), p.id()));
		}
		return new PhotoPlan(new LinkedHashMap<>(cards), plan.excluded(), plan.byAi(), plan.usage());
	}

	/**
	 * 사진 전부 쓰기: 아직 안 쓴 사진(AI가 못 쓴다고 한 사진 포함, 사용자 뜻대로)을 사진이 없는 카드에 차례로 넣는다.
	 * 사진 가능한 카드부터 채우고, choice-v2가 아니면 남은 사진을 구매 안내를 뺀 글 카드에도 넣는다. 장수는 내용 상한을 따르며 남는 사진은 쓰지 않는다.
	 */
	public static PhotoPlan useAll(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos) {
		return useAll(plan, copy, photos, null);
	}

	public static PhotoPlan useAll(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		Map<Integer, UUID> cards = new LinkedHashMap<>(plan.cards());
		var left = new ArrayDeque<UUID>();
		for (AdPhoto p : photos) if (!cards.containsValue(p.id())) left.add(p.id());
		List<CardSpec> specs = copy.specs(choice);
		for (boolean photoCardsOnly : new boolean[] { true, false }) {
			for (int i = 0; i < copy.cards().size() && !left.isEmpty(); i++) {
				CardCopy c = copy.cards().get(i);
				if (cards.containsKey(c.index()) || !c.role().takesSparePhotos()) continue;
				boolean photoCard = i < specs.size() && !specs.get(i).textOnly();
				if (!photoCard && (photoCardsOnly || choice != null && choice.usesCardFlow())) continue;
				UUID next = left.stream()
						.filter(id -> photos.stream().anyMatch(p -> p.id().equals(id) && PhotoRules.matchesSubject(copy, c.index(), p)))
						.findFirst().orElse(null);
				if (next != null) {
					cards.put(c.index(), next);
					left.remove(next);
				}
			}
		}
		return PhotoRules.balance(new PhotoPlan(cards, List.of(), plan.byAi(), plan.usage()), copy, photos, choice);
	}

}
