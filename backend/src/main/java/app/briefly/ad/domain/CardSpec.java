package app.briefly.ad.domain;

import java.util.List;

/**
 * 카드 한 장의 규격.
 *
 * @param photoKind 이 카드에 넣을 사진 종류. null이면 사진 없는 카드. 맞는 사진이 없으면 렌더러가 사진 없는 레이아웃으로 바꾼다.
 * @param allowGeneralKnowledge 정보형 지식 카드처럼 브랜드 사실 대신 "일반 지식"으로 표시해도 되는 카드
 */
public record CardSpec(CardRole role, PhotoKind photoKind, List<SlotSpec> slots, boolean allowGeneralKnowledge) {
	public CardSpec {
		slots = slots == null ? null : List.copyOf(slots);
	}

	public static CardSpec of(CardRole role, PhotoKind photoKind, SlotSpec... slots) {
		return new CardSpec(role, photoKind, List.of(slots), false);
	}

	public static CardSpec knowledge(CardRole role, SlotSpec... slots) {
		return new CardSpec(role, null, List.of(slots), true);
	}

	/** 사진 자리가 없는 카드 (글만). 혼합형 정보형 특징·지식 카드 등 */
	public boolean textOnly() {
		return photoKind == null;
	}

	public SlotSpec slot(String name) {
		return slots.stream().filter(s -> s.name().equals(name)).findFirst().orElse(null);
	}
}
