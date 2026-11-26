package app.briefly.ad.domain;

import java.util.List;
import java.util.Objects;

/** 카드 한 장의 카피. index는 1부터. */
public record CardCopy(int index, CardRole role, PhotoKind photoKind, List<SlotCopy> slots) {
	/** 사진 자리가 없는 카드 (글만). 저장된 카드는 만들 때 규격의 사진 자리를 그대로 지닌다 */
	public boolean textOnly() {
		return photoKind == null;
	}


	public CardCopy {
		slots = slots == null ? List.of() : List.copyOf(slots);
	}

	/** 칸의 글만 바꾸고 사실 번호·일반 지식 표시는 유지한다. */
	public CardCopy withSlotText(String slot, String text) {
		return new CardCopy(index, role, photoKind, slots.stream()
				.map(s -> s.name().equals(slot) ? new SlotCopy(s.name(), text, s.factIds(), s.generalKnowledge()) : s)
				.toList());
	}

	/** 같은 이름의 칸 전체를 바꾼 사본. */
	public CardCopy withSlot(SlotCopy slot) {
		return new CardCopy(index, role, photoKind, slots.stream()
				.map(s -> s.name().equals(slot.name()) ? slot : s).toList());
	}

	/** 근거를 사실 하나로 좁힌 사본. 그 사실을 쓴 칸은 그 번호만 남기고, 다른 칸의 번호는 지운다. */
	public CardCopy withOnlyFact(String factId) {
		return new CardCopy(index, role, photoKind, slots.stream()
				.map(s -> new SlotCopy(s.name(), s.text(), s.factIds().contains(factId) ? List.of(factId) : List.of(), s.generalKnowledge()))
				.toList());
	}

	/** 제목·부제·본문에 구매 안내가 없을 때만 고정 안내 줄을 보인다. */
	public boolean needsProfileLink() {
		return List.of("title", "subtitle", "body").stream()
				.map(this::text).filter(Objects::nonNull)
				.noneMatch(text -> text.replaceAll("\\s+", "").contains("프로필링크"));
	}

	public SlotCopy slot(String name) {
		return slots.stream().filter(s -> name.equals(s.name())).findFirst().orElse(null);
	}

	public String text(String name) {
		SlotCopy s = slot(name);
		return s == null ? null : s.text();
	}
}
