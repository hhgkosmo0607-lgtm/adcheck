package app.briefly.ad.domain.write;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CardSpec;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.check.CopyRule;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdFact;

/** 지적된 칸과 허용된 수정 범위. AI 호출은 하지 않는다. */
public record SlotRepairPlan(List<String> lines, Set<String> allowed, boolean captionFlagged, boolean tagsFlagged) {
	public SlotRepairPlan {
		lines = List.copyOf(lines);
		allowed = Set.copyOf(allowed);
	}

	/** AI의 수정 답을 업무 값으로 받는다. null은 수정하지 않음을 뜻한다. */
	public record Change(int card, String slot, String text, List<String> factIds) {
		public Change {
			factIds = factIds == null ? null : Collections.unmodifiableList(new ArrayList<>(factIds));
		}
	}
	public record Changes(List<Change> slots, String caption, List<String> hashtags) {
		public Changes {
			slots = List.copyOf(slots);
			hashtags = hashtags == null ? null : Collections.unmodifiableList(new ArrayList<>(hashtags));
		}
	}
	/** 지적된 문장들. 다음 시도에서 피할 목록에 더한다 (너무 긴 문장은 앞부분만). */
	public static List<String> flagged(List<Problem> issues) {
		return issues.stream().map(Problem::text).filter(t -> t != null && !t.isBlank())
				.map(t -> t.strip().length() > 60 ? t.strip().substring(0, 60) : t.strip()).distinct().toList();
	}

	public static SlotRepairPlan forIssues(CopyResult copy, Brief brief, List<Problem> issues) {
		List<String> lines = new ArrayList<>();
		var allowed = new HashSet<String>();
		boolean captionFlagged = false;
		boolean tagsFlagged = false;
		for (Problem p : issues) {
			String why = p.ruleLabel() + (p.reason() == null ? "" : ": " + p.reason())
					+ (p.suggestion() == null ? "" : " (예: " + p.suggestion() + ")");
			if (p.card() >= 1 && p.card() <= copy.cards().size()) {
				CardCopy c = copy.cards().get(p.card() - 1);
				CardSpec spec = brief.specs().get(p.card() - 1);
				List<String> slots = p.slot() != null && spec.slot(p.slot()) != null ? List.of(p.slot())
						: c.slots().stream().map(SlotCopy::name).toList();
				for (String name : slots) {
					var ss = spec.slot(name);
					if (ss == null || !allowed.add(p.card() + "/" + name)) continue;
					lines.add("- card " + p.card() + " / slot " + name + " / 최대 " + ss.maxLength() + "자 / 지금: \""
							+ c.text(name) + "\" (지금 " + CopyValidator.length(c.text(name)) + "자) — " + why);
				}
			} else if ("hashtags".equals(p.slot())) {
				tagsFlagged = true;
				lines.add("- 해시태그 (지금: " + String.join(" ", copy.hashtags()) + ") — " + why
						+ (p.text() == null ? "" : " — 문제: \"" + p.text() + "\""));
			} else {
				captionFlagged = true;
				lines.add("- 캡션 — " + why + (p.text() == null ? "" : " — 문제 문장: \"" + p.text() + "\""));
			}
		}
		return new SlotRepairPlan(lines, allowed, captionFlagged, tagsFlagged);
	}

	public CopyResult apply(CopyResult copy, Brief brief, AdContext ctx, List<Problem> issues, Changes changes) {
		List<CardCopy> cards = new ArrayList<>(copy.cards());
		for (Change i : changes.slots()) {
			if (i.slot() == null || i.text() == null || i.text().isBlank()) continue;
			if (!allowed.contains(i.card() + "/" + i.slot())) continue;
			var old = cards.get(i.card() - 1);
			var slots = old.slots().stream().map(sl -> sl.name().equals(i.slot())
					? new SlotCopy(sl.name(), i.text().strip(),
							i.factIds() == null || i.factIds().isEmpty() ? sl.factIds() : i.factIds(),
							sl.generalKnowledge() && !correctedKnowledge(i, issues, ctx))
					: sl).toList();
			cards.set(i.card() - 1, new CardCopy(old.index(), old.role(), old.photoKind(), slots));
		}
		String caption = captionFlagged && changes.caption() != null && !changes.caption().isBlank() ? changes.caption() : copy.caption();
		List<String> tags = tagsFlagged && changes.hashtags() != null && !changes.hashtags().isEmpty() ? changes.hashtags() : copy.hashtags();
		return CopyNormalizer.normalize(copy.withCards(cards).withCaption(caption).withHashtags(tags), brief);
	}
	/** 일반 지식 오류를 지적한 칸을 근거 있는 사실로 다시 쓴 경우에만 표시를 내린다. 문장 의미는 후속 AI 검수가 확인한다. */
	private static boolean correctedKnowledge(Change change, List<Problem> issues, AdContext ctx) {
		return issues.stream().anyMatch(p -> p.card() == change.card() && Objects.equals(p.slot(), change.slot()) && p.rule() == CopyRule.GENERAL_KNOWLEDGE)
				&& change.factIds() != null && !change.factIds().isEmpty()
				&& change.factIds().stream().allMatch(id -> ctx.fact(id).filter(AdFact::hasEvidence).isPresent());
	}

	public static List<String> shortenLines(CopyResult copy, Brief brief, List<Problem> problems) {
		List<String> lines = new ArrayList<>();
		for (Problem p : problems) {
			var card = copy.cards().get(p.card() - 1);
			var spec = brief.specs().get(p.card() - 1).slot(p.slot());
			lines.add("- card " + p.card() + " / slot " + p.slot() + " / 최대 " + spec.maxLength() + "자 / 지금 "
					+ CopyValidator.length(card.text(p.slot())) + "자: \"" + card.text(p.slot()) + "\"");
		}
		return List.copyOf(lines);
	}

	public static CopyResult applyShortened(CopyResult copy, List<Problem> problems, List<Change> changes) {
		List<CardCopy> cards = new ArrayList<>(copy.cards());
		for (Change i : changes) {
			if (i.slot() == null || i.text() == null || i.card() < 1 || i.card() > cards.size()) continue;
			// 고치라고 한 칸만 바꾼다
			if (problems.stream().noneMatch(p -> p.card() == i.card() && i.slot().equals(p.slot()))) continue;
			var old = cards.get(i.card() - 1);
			cards.set(i.card() - 1, old.withSlotText(i.slot(), i.text().strip()));
		}
		return copy.withCards(cards);
	}
}
