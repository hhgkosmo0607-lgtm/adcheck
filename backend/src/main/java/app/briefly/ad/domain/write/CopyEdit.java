package app.briefly.ad.domain.write;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.CoverOption;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;

/** 직접 입력한 칸·태그를 정리하고 표지 다른 안의 근거를 옮긴다. */
public record CopyEdit(List<CardEdit> cards, String caption, List<String> hashtags, Integer coverOption) {
	public CopyEdit {
		cards = cards == null ? null : List.copyOf(cards);
		// null 태그는 정리 단계에서 버린다. 입력 목록은 바깥에서 바꾸지 못하게 복사한다.
		hashtags = hashtags == null ? null : Collections.unmodifiableList(new ArrayList<>(hashtags));
	}

	public record CardEdit(int index, Map<String, String> slots) {
		public CardEdit {
			slots = slots == null ? null : Collections.unmodifiableMap(new HashMap<>(slots));
		}
	}

	public CopyResult apply(CopyResult copy) {
		Map<Integer, Map<String, String>> byCard = new HashMap<>();
		for (CardEdit e : cards() == null ? List.<CardEdit>of() : cards()) {
			if (e.index() < 1 || e.index() > copy.cards().size()) throw new IllegalArgumentException("없는 카드: " + e.index());
			byCard.put(e.index(), e.slots() == null ? Map.of() : e.slots());
		}
		List<CardCopy> cards = new ArrayList<>();
		for (CardCopy c : copy.cards()) {
			Map<String, String> changes = byCard.getOrDefault(c.index(), Map.of());
			for (String name : changes.keySet()) {
				if (c.slot(name) == null) throw new IllegalArgumentException(c.index() + "번 카드에 '" + name + "' 칸이 없습니다");
			}
			List<SlotCopy> slots = c.slots().stream()
					.map(s -> changes.containsKey(s.name())
							? new SlotCopy(s.name(), strip(changes.get(s.name())), s.factIds(), s.generalKnowledge())
							: s)
					.toList();
			cards.add(new CardCopy(c.index(), c.role(), c.photoKind(), slots));
		}
		String caption = caption() == null ? copy.caption() : caption().strip();
		List<String> tags = hashtags() == null ? copy.hashtags().stream().limit(TemplateType.HASHTAG_MAX).toList()
				: hashtags().stream().filter(Objects::nonNull).map(t -> t.strip().replace(" ", ""))
						.filter(t -> !t.isEmpty() && !t.equals("#"))
						.map(t -> t.startsWith("#") ? t : "#" + t).distinct().toList();
		List<CoverOption> options = new ArrayList<>(copy.coverOptions());
		if (coverOption() != null && (coverOption() < 0 || coverOption() >= options.size()))
			throw new IllegalArgumentException("없는 표지 다른 안: " + coverOption());
		if (!cards.isEmpty()) {
			CardCopy cover = cards.getFirst();
			CoverOption selected = coverOption() != null ? options.get(coverOption())
					: options.stream().filter(o -> Objects.equals(o.title(), cover.text("title"))
							&& Objects.equals(strip(o.subtitle()), strip(cover.text("subtitle")))).findFirst().orElse(null);
			CardCopy original = copy.cards().getFirst();
			if (selected != null && (coverOption() != null || !Objects.equals(original.text("title"), cover.text("title"))
					|| !Objects.equals(strip(original.text("subtitle")), strip(cover.text("subtitle"))))) {
				var facts = original.slots().stream().flatMap(slot -> slot.factIds().stream()).distinct().toList();
				options.set(coverOption() != null ? coverOption() : options.indexOf(selected),
						new CoverOption(null, original.text("title"), original.text("subtitle"), facts));
				// 선택한 문장의 근거도 함께 옮긴다
				cards.set(0, new CardCopy(cover.index(), cover.role(), cover.photoKind(), cover.slots().stream()
						.map(slot -> "title".equals(slot.name()) || "subtitle".equals(slot.name())
								? new SlotCopy(slot.name(), slot.text(), selected.factIds(), false) : slot).toList()));
			}
		}
		return new CopyResult(copy.template(), cards, caption, tags, options, copy.subject());
	}

	private static String strip(String s) {
		return s == null ? "" : s.strip();
	}
}
