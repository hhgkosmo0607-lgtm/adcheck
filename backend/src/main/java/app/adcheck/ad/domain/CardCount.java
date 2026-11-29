package app.adcheck.ad.domain;

import java.util.List;

import app.adcheck.ad.domain.look.AdExtras;

/** 틀·사실·사진·제작 대상에 맞춘 카드 장수. JSON과 DB에는 숫자 값만 쓴다. */
public record CardCount(int value) {
	public record Range(int min, int max) {
		public boolean contains(int count) {
			return count >= min && count <= max;
		}

		public CardCount atLeast(CardCount count) {
			return new CardCount(Math.max(min, count.value()));
		}

		public String templateMessage(TemplateType template) {
			return template.label() + "은(는) " + min + "~" + max + "장으로 만들 수 있어요";
		}

		public String mixedMessage() {
			return "지금 자료로는 혼합형을 " + min + "~" + max + "장으로 만들 수 있어요";
		}

		public String subjectMessage() {
			return "고른 제품과 구성을 소개하려면 " + min + "~" + max + "장이 필요해요";
		}
	}

	/** 사진 두 장부터, 최대 열 장. 사용자가 고른 장수와 무관하다. */
	public static CardCount forPhotos(int photos) {
		if (photos < 2) throw new IllegalArgumentException("사진만 구성은 사진이 2장 이상 필요해요");
		return new CardCount(Math.min(TemplateType.MAX_CARDS, photos));
	}

	public static CardCount forMixed(int facts, boolean scene, boolean details, AdExtras extras) {
		return new CardCount(MixedFlow.specs(facts, scene, details, false, extras, null).size());
	}

	public static Range forMixedRange(int facts, boolean scene, boolean details, AdExtras extras) {
		return forMixedRange(facts, scene, details, false, extras);
	}

	public static Range forMixedRange(int facts, boolean scene, boolean details, boolean photo, AdExtras extras) {
		return new Range(3, MixedFlow.specs(facts, scene, details, photo, extras, null).size());
	}

	public static Range forTemplate(TemplateType template) {
		return new Range(template.minCards(), TemplateType.MAX_CARDS);
	}

	public static Range forSubject(TemplateType template, AdSubject subject) {
		if (template.cardsForPhotos() && subject.singleProduct()) return forTemplate(template);
		int min = Math.max(template.minCards(), subject.productIds().size() + (subject.mode() == AdSubject.Mode.TOPIC ? 3 : 2));
		return new Range(min, TemplateType.MAX_CARDS);
	}

	/**
	 * 사실 수에 표지·안내 두 장을 더하고 틀의 최소~기본 장수 안으로 맞춘다.
	 * 가운데 카드가 사실보다 많으면 같은 말이 반복되기 때문이다. 사실 하나도 줄인다. 원래 장수 8장을 쓰면 같은 사실 카드가 3장 반복됐다 (10/15).
	 */
	public static CardCount auto(TemplateType template, int facts) {
		return new CardCount(Math.max(template.minCards(), Math.min(TemplateType.DEFAULT_CARDS, facts + 2)));
	}

	/** 일반 제품은 사진 수 때문에 카드 장수를 늘리지 않는다. */
	public static CardCount toFitPhotos(TemplateType template, int current, int photos) {
		return new CardCount(Math.max(template.minCards(), Math.min(TemplateType.MAX_CARDS, current)));
	}

	/** 내용 카드 수로 상한을 찾는다. 틀 최소 장수를 우선한다. */
	public static CardCount forProduct(TemplateType template, Integer requested, int facts, int photos) {
		int current = requested == null ? TemplateType.DEFAULT_CARDS : requested;
		if (template.automaticCount()) return new CardCount(current);
		int capacity = template.contentCapacity(facts, photos);
		int capped = template.minCards();
		for (int n = template.minCards(); n <= Math.min(current, TemplateType.MAX_CARDS); n++) {
			if (template.cards(n).stream().filter(c -> c.role().needsContentFact()).count() <= capacity) capped = n;
		}
		return new CardCount(capped);
	}

	public static List<CopyNotice> notices(Brief brief) {
		return brief.adjustment() == null ? List.of() : List.of(brief.adjustment().notice());
	}

	/** 여러 제품·주제는 표지·안내를 뺀 카드에 사진을 넣는다. */
	public static CardCount toFitSubjectPhotos(int current, int photos) {
		return new CardCount(Math.max(current, Math.min(TemplateType.MAX_CARDS, photos + 2)));
	}

	/** 초안의 장수를 틀 범위 안으로 자른다. 고르지 않은 값은 그대로 둔다. */
	public static Integer clamp(TemplateType template, Integer count) {
		if (count == null) return null;
		Range range = forTemplate(template);
		return Math.max(range.min(), Math.min(range.max(), count));
	}
}
