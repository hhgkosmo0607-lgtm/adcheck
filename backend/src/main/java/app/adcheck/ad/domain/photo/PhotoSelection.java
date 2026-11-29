package app.adcheck.ad.domain.photo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.PhotoKind;
import app.adcheck.ad.domain.context.AdPhoto;
import app.adcheck.ad.domain.look.CreativeChoice;

/**
 * 이 문안의 카드에 이 사진들을 배정하고, 대표 사진·구성·전부 쓰기 조건에 맞춘다.
 * 입력 사진의 종류·순서·제품별 사용 횟수를 본다.
 *
 * @param copy   사진을 넣을 문안
 * @param photos 고를 수 있는 사진 (맨 앞 사진이 대표)
 */
public record PhotoSelection(CopyResult copy, List<AdPhoto> photos) {
	public PhotoSelection {
		photos = List.copyOf(photos);
	}

	/** 사진만 구성: 사용자가 정한 순서 그대로 카드 1장부터 넣는다 (맨 앞 사진이 표지). */
	public PhotoPlan inOrder() {
		var ordered = photos.stream().filter(p -> p.kind() != AdPhoto.Kind.LOGO).limit(copy.cards().size()).toList();
		var cards = new LinkedHashMap<Integer, UUID>();
		for (int i = 0; i < ordered.size(); i++) cards.put(copy.cards().get(i).index(), ordered.get(i).id());
		return new PhotoPlan(cards, List.of(), false, null);
	}

	/** 혼합형 AI 없이: 장면 카드는 사용 장면 사진만 쓴다. 나머지 카드는 같은 종류 우선, 후기만 제품 사진으로 대체한다. 표지는 맨 앞 사진. */
	public PhotoPlan forMixed() {
		var cards = new LinkedHashMap<Integer, UUID>();
		var ordered = new ArrayList<>(copy.cards());
		ordered.sort(Comparator.comparingInt(c -> c.role().scenePhotoOnly() ? 0 : 1));
		for (var card : ordered) {
			CardSpec spec = copy.specs().get(card.index() - 1);
			if (spec.textOnly()) continue;
			PhotoKind kind = spec.photoKind();
			var next = photos.stream().filter(p -> !cards.containsValue(p.id()) && p.kind() != AdPhoto.Kind.LOGO)
					.filter(p -> p.kind().name().equals(kind.name()) || card.role().fallsBackToProductPhoto() && p.kind() == AdPhoto.Kind.PRODUCT)
					.min(Comparator.comparingInt(p -> p.kind().name().equals(kind.name()) ? 0 : 1));
			next.ifPresent(p -> cards.put(card.index(), p.id()));
		}
		return fitMixed(withCover(new PhotoPlan(cards, List.of(), false, null), null));
	}

	/** AI 없이: 카드 틀이 권하는 사진 종류대로, 같은 종류가 여러 장이면 돌아가며 넣는다. choice가 null이면 선택 없음. */
	public PhotoPlan byKind(CreativeChoice choice) {
		if (copy.subject() != null && copy.subject().grouped()) return balance(PhotoPlan.none(), choice);
		Map<PhotoKind, List<AdPhoto>> pool = new EnumMap<>(PhotoKind.class);
		for (AdPhoto p : photos) {
			PhotoKind k = switch (p.kind()) {
				case PRODUCT -> PhotoKind.PRODUCT;
				case SCENE -> PhotoKind.SCENE;
				case DETAIL -> PhotoKind.DETAIL;
				case LOGO -> null;
			};
			if (k != null) pool.computeIfAbsent(k, x -> new ArrayList<>()).add(p);
		}
		Map<PhotoKind, Integer> used = new EnumMap<>(PhotoKind.class);
		Map<Integer, UUID> cards = new LinkedHashMap<>();
		List<CardSpec> specs = copy.specs(choice);
		for (int i = 0; i < specs.size() && i < copy.cards().size(); i++) {
			PhotoKind kind = specs.get(i).photoKind();
			final int cardIndex = copy.cards().get(i).index();
			List<AdPhoto> list = kind == null ? List.of() : pool.getOrDefault(kind, List.of()).stream()
					.filter(p -> copy.matchesSubject(cardIndex, p)).toList();
			if (kind != null && list.isEmpty() && copy.subject() != null)
				list = photos.stream().filter(p -> copy.matchesSubject(cardIndex, p)).toList();
			if (list.isEmpty()) continue;
			int n = used.merge(kind, 1, Integer::sum) - 1;
			cards.put(copy.cards().get(i).index(), list.get(n % list.size()).id());
		}
		return new PhotoPlan(cards, List.of(), false, null);
	}

	/** 여러 제품은 카드 순서대로 배정한다. 같은 제품의 안 쓴 사진을 종류보다 먼저 고른다. choice가 null이면 선택 없음. */
	public PhotoPlan balance(PhotoPlan plan, CreativeChoice choice) {
		if (copy.subject() == null || !copy.subject().grouped()) return plan;
		var rejected = plan.excluded().stream().map(PhotoPlan.Excluded::photoId).collect(Collectors.toSet());
		Map<UUID, Integer> used = new HashMap<>();
		Map<Integer, UUID> cards = new LinkedHashMap<>();
		List<CardSpec> specs = copy.specs(choice);
		for (int i = 0; i < copy.cards().size(); i++) {
			int index = copy.cards().get(i).index();
			PhotoKind kind = specs.get(i).photoKind();
			UUID suggested = plan.cards().get(index);
			if (kind == null && suggested == null) continue;
			List<AdPhoto> pool = photos.stream()
					.filter(p -> p.kind() != AdPhoto.Kind.LOGO && !rejected.contains(p.id()) && copy.matchesSubject(index, p)).toList();
			int least = pool.stream().mapToInt(p -> used.getOrDefault(p.id(), 0)).min().orElse(0);
			AdPhoto next = pool.stream().filter(p -> used.getOrDefault(p.id(), 0) == least)
					.min(Comparator.comparingInt(p -> p.id().equals(suggested) ? 0
							: kind != null && p.kind().name().equals(kind.name()) ? 1 : 2)).orElse(null);
			if (next != null) {
				cards.put(index, next.id());
				used.merge(next.id(), 1, Integer::sum);
			}
		}
		return new PhotoPlan(cards, plan.excluded(), plan.byAi(), plan.usage());
	}

	/**
	 * 맨 앞 사진이 대표(사용자 결정 10/21): 표지 카드에 사진이 들어가는 구성이면 맨 앞 사진을 표지에 둔다.
	 * AI가 그 사진을 다른 카드에 골랐으면 표지에 있던 사진과 자리를 바꾸고, 쓸 수 없다고 뺐어도 표지에는 쓴다.
	 * 여러 제품 광고는 제품별 배분(balance)이 정하므로 그대로 둔다.
	 */
	public PhotoPlan withCover(PhotoPlan plan, CreativeChoice choice) {
		plan = fillContent(plan);
		if (!copy.fixesCover(choice)) return plan;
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
		return fillContent(new PhotoPlan(new LinkedHashMap<>(cards), excluded, plan.byAi(), plan.usage()));
	}

	private PhotoPlan fillContent(PhotoPlan plan) {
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
	public PhotoPlan fitMixed(PhotoPlan plan) {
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
			var rejected = plan.excluded().stream().map(PhotoPlan.Excluded::photoId).collect(Collectors.toSet());
			photos.stream().filter(p -> p.kind() == AdPhoto.Kind.SCENE && !cards.containsValue(p.id()))
					.min(Comparator.comparingInt(p -> rejected.contains(p.id()) ? 1 : 0))
					.ifPresent(p -> cards.put(card.index(), p.id()));
		}
		return new PhotoPlan(new LinkedHashMap<>(cards), plan.excluded(), plan.byAi(), plan.usage());
	}

	/**
	 * 사진 전부 쓰기: 아직 안 쓴 사진(AI가 못 쓴다고 한 사진 포함, 사용자 뜻대로)을 사진이 없는 카드에 차례로 넣는다.
	 * 사진 가능한 카드부터 채우고, choice-v2가 아니면 남은 사진을 구매 안내를 뺀 글 카드에도 넣는다. 장수는 내용 상한을 따르며 남는 사진은 쓰지 않는다.
	 * choice가 null이면 선택 없음.
	 */
	public PhotoPlan useAll(PhotoPlan plan, CreativeChoice choice) {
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
						.filter(id -> photos.stream().anyMatch(p -> p.id().equals(id) && copy.matchesSubject(c.index(), p)))
						.findFirst().orElse(null);
				if (next != null) {
					cards.put(c.index(), next);
					left.remove(next);
				}
			}
		}
		return balance(new PhotoPlan(cards, List.of(), plan.byAi(), plan.usage()), choice);
	}
}
