package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import app.adcheck.ad.domain.AdSubject;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardFlow;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.MixedFlow;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.SlotSpec;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.CreativeMaterials;
import app.adcheck.ad.domain.write.FactReferences;

/**
 * 자동 검사 (설계서 8장 3번): 형식(카드 수·역할), 길이(칸별 최대 글자 수), 근거(장점 문장마다 사실 번호).
 * AI 없이 코드로만 검사한다. 통과하지 못하면 이 문제 목록을 붙여 다시 시킨다.
 */
public final class CopyValidator {

	private CopyValidator() {
	}

	public static int length(String text) {
		return text == null ? 0 : text.codePointCount(0, text.length());
	}

	public static List<Problem> validate(CopyResult copy, Brief brief, AdContext ctx) {
		var problems = new ArrayList<Problem>();
		TemplateType t = brief.template();
		List<CardSpec> specs = brief.specs();
		if (copy.cards().size() != specs.size()) {
			problems.add(Problem.format(0, null, CopyRule.CARD_COUNT,
					"카드가 " + specs.size() + "장이어야 하는데 " + copy.cards().size() + "장입니다"));
			return problems;
		}
		Set<String> known = new HashSet<>();
		ctx.facts().forEach(f -> known.add(f.code()));
		boolean keyUsed = copy.cards().stream().filter(c -> c.role() == CardRole.COVER || c.role() == CardRole.BENEFIT)
				.flatMap(c -> c.slots().stream()).anyMatch(slot -> ctx.fact(brief.keyFactId())
						.map(f -> FactReferences.overlap(slot.text(), f) > 0).orElse(false));

		for (int i = 0; i < specs.size(); i++) {
			CardSpec spec = specs.get(i);
			CardCopy card = copy.cards().get(i);
			int n = i + 1;
			if (card.role() != spec.role()) {
				problems.add(Problem.format(n, null, CopyRule.CARD_ROLE,
						n + "번 카드는 " + spec.role().name() + "(" + spec.role().label() + ")여야 합니다"));
				continue;
			}
			for (SlotCopy slot : card.slots()) {
				if (spec.slot(slot.name()) == null) {
					problems.add(Problem.format(n, slot.name(), CopyRule.UNKNOWN_SLOT, "이 카드에는 " + slot.name() + " 칸이 없습니다"));
				}
			}
			for (SlotSpec ss : spec.slots()) {
				SlotCopy slot = card.slot(ss.name());
				String text = slot == null ? null : slot.text();
				if (text == null || text.isBlank()) {
					if (ss.required()) problems.add(Problem.format(n, ss.name(), CopyRule.EMPTY_SLOT, "필수 칸이 비어 있습니다"));
					continue;
				}
				int len = length(text);
				if (len > ss.maxLength()) {
					problems.add(Problem.format(n, ss.name(), CopyRule.LENGTH,
							"최대 " + ss.maxLength() + "자인데 " + len + "자입니다. 더 짧게 쓰세요: \"" + text + "\""));
				}
				for (String id : slot.factIds()) {
					if (brief.subject() != null && (brief.subject().grouped() || brief.subject().mode() == AdSubject.Mode.TOPIC)) {
						int owner = brief.subject().productIndex(n, specs.size());
						if (owner >= 0 && !id.startsWith(brief.subject().prefix(owner)))
							problems.add(Problem.format(n, ss.name(), CopyRule.PRODUCT_OWNER, "이 카드에는 " + brief.subject().prefix(owner) + " 사실만 쓸 수 있습니다"));
					}
					if (!known.contains(id)) {
						problems.add(Problem.format(n, ss.name(), CopyRule.UNKNOWN_FACT, id + "는 사실 목록에 없습니다"));
					} else if (ctx.fact(id).map(f -> !f.hasEvidence()).orElse(false) && ss.claim()) {
						problems.add(Problem.format(n, ss.name(), CopyRule.UNSUPPORTED_FACT,
								id + "는 근거가 없어 장점 문장에 쓸 수 없습니다"));
					}
					if (id.equals(brief.keyFactId())) keyUsed = true;
				}
				if (ss.claim() && slot.factIds().isEmpty() && ConcreteClaims.requiresEvidence(text)
						&& !(spec.allowGeneralKnowledge() && slot.generalKnowledge())) {
					problems.add(Problem.format(n, ss.name(), CopyRule.FACT_REFERENCE,
							"장점 문장에는 사실 번호(factIds)가 있어야 합니다"
									+ (spec.allowGeneralKnowledge() ? " (일반 지식이면 generalKnowledge=true)" : "")));
				}
				if (slot.generalKnowledge() && !spec.allowGeneralKnowledge()) {
					problems.add(Problem.format(n, ss.name(), CopyRule.GENERAL_KNOWLEDGE,
							"이 카드에는 일반 지식을 쓸 수 없습니다. 사실 목록의 사실만 쓰세요"));
				}
			}
		}
		if (t.writesCardCopy() && !keyUsed && brief.keyFactId() != null) {
			problems.add(Problem.format(0, null, CopyRule.KEY_MESSAGE,
					"핵심 메시지(" + brief.keyFactId() + ")를 쓰는 카드가 하나도 없습니다"));
		}
		if (copy.caption() == null || copy.caption().isBlank()) {
			problems.add(Problem.format(0, "caption", CopyRule.CAPTION, "캡션이 비어 있습니다"));
		} else if (length(copy.caption()) > TemplateType.CAPTION_MAX) {
			problems.add(Problem.format(0, "caption", CopyRule.CAPTION_LENGTH, "캡션은 " + TemplateType.CAPTION_MAX + "자 이내여야 합니다"));
		}
		if (copy.hashtags().size() > TemplateType.HASHTAG_MAX) {
			problems.add(Problem.format(0, "hashtags", CopyRule.HASHTAG_COUNT, "해시태그는 " + TemplateType.HASHTAG_MAX + "개 이내여야 합니다"));
		}
		var choice = brief.look().creativeChoice();
		problems.addAll(CardFlow.validate(copy, choice));
		if (brief.template().assignsFeatureFacts()) problems.addAll(new MixedFlow(brief).validate(copy));
		CreativeMaterials.material(choice).ifPresent(material -> problems.addAll(material.validate(copy, brief)));
		if (brief.look().extras() != null) brief.look().extras().materials().forEach(m -> problems.addAll(m.validate(copy, brief)));
		return problems;
	}
}
