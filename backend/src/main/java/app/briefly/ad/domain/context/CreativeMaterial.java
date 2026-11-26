package app.briefly.ad.domain.context;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import app.briefly.ad.domain.AdSubject;
import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.check.CopyRule;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.look.CreativeEvidence;
import app.briefly.shared.domain.error.BadRequestException;

/** 자료 대조·광고별 사실·문안 검사를 자료 종류가 맡는다. */
public sealed interface CreativeMaterial permits ComparisonMaterial, ReviewMaterial, OfferMaterial {
	CreativeEvidence.Material evidence();
	AdContext apply(AdContext ctx, AdSubject subject, LocalDate today);

	default List<String> requiredText() { return evidence().requiredText(); }

	default void checkForNew(LocalDate today) { }

	default List<Problem> validate(CopyResult copy) {
		var problems = new ArrayList<Problem>();
		for (String required : requiredText()) {
			if (copy.caption() == null || !copy.caption().contains(required))
				problems.add(Problem.format(0, "caption", CopyRule.REQUIRED_MATERIAL, "캡션에 다음 내용을 그대로 표시해주세요: " + required, required));
		}
		return problems;
	}

	default List<Problem> validate(CopyResult copy, Brief brief) { return validate(copy); }

	/** 필수 글은 역할이 정해진 카드의 칸에 있어야 부분 수정할 수 있다. */
	static List<Problem> requiredOn(CopyResult copy, CardRole role, List<String> required) {
		var card = copy.cards().stream().filter(c -> c.role() == role).findFirst().orElse(null);
		if (card == null) return List.of(Problem.format(0, null, CopyRule.REQUIRED_CARD, role.label() + " 카드가 필요해요"));
		var problems = new ArrayList<Problem>();
		for (String text : required) {
			if (card.slots().stream().noneMatch(s -> s.text() != null && s.text().contains(text)))
				problems.add(Problem.format(card.index(), "body", CopyRule.REQUIRED_MATERIAL, role.label() + " 카드에 그대로 표시해주세요: " + text, text));
		}
		return problems;
	}

	static void requireSingle(AdContext ctx, UUID id) {
		if (ctx.products().size() != 1 || ctx.product() == null || !ctx.product().id().equals(id))
			throw new BadRequestException("후기·혜택형은 해당 제품 하나를 골라주세요");
	}
}
