package app.adcheck.ad.domain.check;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.Genre;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.shared.domain.wording.MedicalWords;

/**
 * 법규 검수의 규칙 기반 부분 (공통 기준 + 화장품·식품별 기준).
 * AI 검수 앞에서 확실한 금지 표현을 먼저 잡는다. AI가 놓쳐도 여기서 걸리므로 "금지 표현 테스트 전부 잡기"를 보장한다.
 */
public final class ComplianceRules {

	private ComplianceRules() {
	}

	/** 화장품법 기준을 적용할지: 이번 광고의 장르가 화장품이거나 브랜드 품목 분류가 화장품 */
	public static boolean cosmetics(Genre genre, AdContext ctx) {
		return ComplianceProfile.cosmetics(genre, ctx);
	}

	/** 식품 장르 또는 일반 식품 브랜드인지. 건강기능식품 분류는 별개다. */
	public static boolean food(Genre genre, AdContext ctx) {
		return ComplianceProfile.food(genre, ctx);
	}

	/** 질병·치료 표현 중 문장에 든 것 (장점 후보 거르기용) */
	public static List<String> medicalTerms(String text) {
		return MedicalWords.in(text);
	}

	/** 근거가 있어야 쓸 수 있는 최상급·효능 표현 중 문장에 든 것 */
	public static List<String> claimTerms(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		return java.util.stream.Stream.concat(Superlatives.SUPERLATIVES.stream(), EfficacyClaims.EFFICACY.stream()).filter(lower::contains).toList();
	}

	/** 장르를 모를 때 (브랜드 품목 분류로만 판단) */
	public static List<Problem> check(CopyResult copy, AdContext ctx) {
		return check(copy, ctx, null);
	}

	public static List<Problem> check(CopyResult copy, AdContext ctx, Genre genre) {
		var rules = ComplianceProfile.of(genre, ctx).rules();
		var problems = new ArrayList<Problem>();
		var evidenced = ctx.facts().stream().filter(AdFact::hasEvidence).toList();
		for (CardCopy card : copy.cards()) {
			for (SlotCopy slot : card.slots()) {
				// 사실 번호를 단 칸은 그 사실로만, 번호가 없는 칸(제목 등)은 근거 있는 사실 전체에서 근거를 찾는다
				var facts = slot.factIds().isEmpty() ? evidenced
						: slot.factIds().stream().map(ctx::fact).flatMap(Optional::stream).toList();
				checkText(problems, card.index(), slot.name(), slot.text(), facts, ctx, rules);
			}
		}
		checkText(problems, 0, "caption", copy.caption(), evidenced, ctx, rules);
		for (String tag : copy.hashtags()) {
			checkText(problems, 0, "hashtags", tag, evidenced, ctx, rules);
		}
		return problems;
	}

	private static void checkText(List<Problem> out, int card, String slot, String text, List<AdFact> allowedBy,
			AdContext ctx, List<ComplianceRule> rules) {
		if (text == null || text.isBlank()) return;
		String lower = text.toLowerCase(Locale.ROOT);
		// 브랜드명·제품명 자체는 금지 표현 검사에서 뺀다 (금지 표현 "니트" + 제품 "무신사 니트"처럼 겹치면
		// 제품 이름을 쓸 때마다 걸려 광고를 만들 수 없다)
		var checked = new Checked(card, slot, text, lower, withoutNames(lower, ctx), allowedBy);
		for (ComplianceRule rule : rules) {
			rule.check(checked, out);
		}
	}

	private static String withoutNames(String lowerText, AdContext ctx) {
		String out = lowerText;
		if (ctx.product() != null && ctx.product().name() != null && !ctx.product().name().isBlank()) {
			out = out.replace(ctx.product().name().toLowerCase(Locale.ROOT), " ");
		}
		if (ctx.brand().name() != null && !ctx.brand().name().isBlank()) {
			out = out.replace(ctx.brand().name().toLowerCase(Locale.ROOT), " ");
		}
		return out;
	}

}
