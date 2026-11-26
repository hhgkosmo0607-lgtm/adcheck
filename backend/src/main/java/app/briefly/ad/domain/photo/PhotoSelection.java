package app.briefly.ad.domain.photo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.briefly.ad.domain.CardCount;
import app.briefly.ad.domain.CardSpec;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.PhotoKind;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.context.AdPhoto;
import app.briefly.ad.domain.look.CreativeChoice;

/** 입력 사진의 종류·순서·제품별 사용 횟수로 배정한다. */
final class PhotoSelection {
	private PhotoSelection() {}

	/** 사진만 구성: 사용자가 정한 순서 그대로 카드 1장부터 넣는다 (맨 앞 사진이 표지). */
	public static PhotoPlan inOrder(CopyResult copy, List<AdPhoto> photos) {
		var ordered = photos.stream().filter(p -> p.kind() != AdPhoto.Kind.LOGO).limit(copy.cards().size()).toList();
		var cards = new LinkedHashMap<Integer, UUID>();
		for (int i = 0; i < ordered.size(); i++) cards.put(copy.cards().get(i).index(), ordered.get(i).id());
		return new PhotoPlan(cards, List.of(), false, null);
	}

	/** 혼합형 AI 없이: 장면 카드는 사용 장면 사진만 쓴다. 나머지 카드는 같은 종류 우선, 후기만 제품 사진으로 대체한다. 표지는 맨 앞 사진. */
	public static PhotoPlan forMixed(CopyResult copy, List<AdPhoto> photos) {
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
		return PhotoRules.fitMixed(PhotoRules.withCover(new PhotoPlan(cards, List.of(), false, null), copy, photos, null), copy, photos);
	}

	/** 표지를 맨 앞 사진으로 정하는 구성인지: 표지에 사진이 들어가고, 여러 제품을 나눠 싣는 광고가 아닐 때. AI 지시문도 이것을 본다 */
	public static boolean fixesCover(CopyResult copy, CreativeChoice choice) {
		if (copy.subject() != null && copy.subject().grouped() || copy.cards().isEmpty()) return false;
		List<CardSpec> specs = copy.specs(choice);
		return !specs.isEmpty() && !specs.getFirst().textOnly();
	}

	/** 사진 수 때문에 장수를 늘리지 않고 틀 범위 안으로 맞춘다 */
	public static int countForAllPhotos(TemplateType template, int current, int photoCount) {
		return CardCount.toFitPhotos(template, current, photoCount).value();
	}

	/** AI 없이: 카드 틀이 권하는 사진 종류대로, 같은 종류가 여러 장이면 돌아가며 넣는다. */
	public static PhotoPlan byKind(CopyResult copy, List<AdPhoto> photos) {
		return byKind(copy, photos, null);
	}

	public static PhotoPlan byKind(CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		if (copy.subject() != null && copy.subject().grouped()) return balance(PhotoPlan.none(), copy, photos, choice);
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
					.filter(p -> PhotoRules.matchesSubject(copy, cardIndex, p)).toList();
			if (kind != null && list.isEmpty() && copy.subject() != null)
				list = photos.stream().filter(p -> PhotoRules.matchesSubject(copy, cardIndex, p)).toList();
			if (list.isEmpty()) continue;
			int n = used.merge(kind, 1, Integer::sum) - 1;
			cards.put(copy.cards().get(i).index(), list.get(n % list.size()).id());
		}
		return new PhotoPlan(cards, List.of(), false, null);
	}

	/** 여러 제품은 카드 순서대로 배정한다. 같은 제품의 안 쓴 사진을 종류보다 먼저 고른다. */
	public static PhotoPlan balance(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos) {
		return balance(plan, copy, photos, null);
	}

	public static PhotoPlan balance(PhotoPlan plan, CopyResult copy, List<AdPhoto> photos, CreativeChoice choice) {
		if (copy.subject() == null || !copy.subject().grouped()) return plan;
		var rejected = plan.excluded().stream().map(PhotoPlan.Excluded::photoId).collect(java.util.stream.Collectors.toSet());
		Map<UUID, Integer> used = new HashMap<>();
		Map<Integer, UUID> cards = new LinkedHashMap<>();
		List<CardSpec> specs = copy.specs(choice);
		for (int i = 0; i < copy.cards().size(); i++) {
			int index = copy.cards().get(i).index();
			PhotoKind kind = specs.get(i).photoKind();
			UUID suggested = plan.cards().get(index);
			if (kind == null && suggested == null) continue;
			List<AdPhoto> pool = photos.stream()
					.filter(p -> p.kind() != AdPhoto.Kind.LOGO && !rejected.contains(p.id()) && PhotoRules.matchesSubject(copy, index, p)).toList();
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

}
