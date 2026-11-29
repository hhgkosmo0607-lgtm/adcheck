package app.adcheck.ad.domain.write;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CardRole;
import app.adcheck.ad.domain.CardSpec;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.CoverOption;
import app.adcheck.ad.domain.MixedFlow;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.ComplianceRules;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.ad.domain.context.AdContext;

/** 카피 값을 정리하고 쓸 수 있는 표지 다른 안을 남긴다. */
public final class CopyNormalizer {


	/**
	 * '일반 지식' 표시는 정보형 지식 카드나 장점 문장에서만 뜻이 있다. 고민 카드의 질문처럼 주장이 아닌 칸에 AI가 붙인 표시는 지운다
	 * (실제 광고에서 이 표시 하나로 카피 전체가 세 번 다 실패했다). 장점 칸의 표시는 그대로 두어 자동 검사가 잡게 한다.
	 */
	public static boolean keepsKnowledgeFlag(CardSpec spec, String slot) {
		if (spec == null || spec.allowGeneralKnowledge()) return true;
		var ss = spec.slot(slot);
		return ss != null && ss.claim();
	}

	/** 카드 번호·사진 종류는 규격에서 채운다 (AI가 정하지 않음). 혼합형 특징 카드의 근거 번호는 정해 둔 사실로 좁힌다. */
	public static CopyResult normalize(CopyResult raw, Brief brief) {
		return normalize(raw, brief, null);
	}

	public static CopyResult normalize(CopyResult raw, Brief brief, AdContext ctx) {
		List<CardSpec> specs = brief.specs();
		List<CardCopy> cards = new ArrayList<>();
		for (int i = 0; i < raw.cards().size(); i++) {
			CardCopy c = raw.cards().get(i);
			var photo = i < specs.size() ? specs.get(i).photoKind() : null;
			CardSpec spec = i < specs.size() ? specs.get(i) : null;
			int number = i + 1;
			var slots = c.slots().stream()
					.map(s -> ctx == null ? s : FactReferences.normalize(s, brief, ctx, number,
							spec != null && spec.slot(s.name()) != null && spec.slot(s.name()).claim()))
					.map(s -> new SlotCopy(s.name(), s.text() == null ? null : s.text().strip(), s.factIds(),
							s.generalKnowledge() && keepsKnowledgeFlag(spec, s.name())))
					// 상세 카드의 표는 제품 상세 정보를 입력 그대로 그린다. AI가 표 값을 따로 보내도 규격에 없는 칸은 버린다
					.filter(s -> spec == null || spec.role() != CardRole.SPEC || spec.slot(s.name()) != null)
					.toList();
			cards.add(new CardCopy(i + 1, c.role(), photo, slots));
		}
		List<String> tags = raw.hashtags().stream()
				.map(String::strip).filter(t -> !t.isEmpty())
				.map(t -> t.startsWith("#") ? t : "#" + t)
				.map(t -> t.replace(" ", ""))
				.distinct().limit(TemplateType.HASHTAG_MAX).toList();
		return new MixedFlow(brief).keepFeatureFacts(new CopyResult(brief.template(), cards, raw.caption() == null ? null : raw.caption().strip(), tags,
				raw.coverOptions(), brief.subject()));
	}

	/** 다른 안에는 무료 규칙 검사만 한다. 본문·캡션의 문제 때문에 다른 안을 버리지 않는다. */
	public static CopyResult filterCoverOptions(CopyResult copy, Brief brief, AdContext ctx) {
		List<CoverOption> options = new ArrayList<>();
		var originalProblems = CopyValidator.validate(copy, brief, ctx);
		if (!copy.cards().isEmpty()) {
			CardCopy cover = copy.cards().getFirst();
			CardSpec spec = brief.specs().getFirst();
			for (CoverOption raw : copy.coverOptions()) {
				String title = raw.title() == null ? "" : raw.title().strip();
				String subtitle = raw.subtitle() == null ? "" : raw.subtitle().strip();
				if (title.isEmpty() || title.equals(cover.text("title"))
						|| options.stream().anyMatch(o -> o.title().equals(title))) continue;
				if (CopyValidator.length(title) > spec.slot("title").maxLength()
						|| CopyValidator.length(subtitle) > spec.slot("subtitle").maxLength()) continue;
				var candidate = new CardCopy(1, cover.role(), cover.photoKind(), List.of(
						new SlotCopy("title", title, raw.factIds(), false),
						new SlotCopy("subtitle", subtitle, raw.factIds(), false)));
				var onlyCover = new CopyResult(copy.template(), List.of(candidate), null, List.of());
				if (!ComplianceRules.check(onlyCover, ctx, brief.genre()).isEmpty()) continue;
				var cards = new ArrayList<>(copy.cards());
				cards.set(0, candidate);
				var changed = copy.withCards(cards).withCoverOptions(List.of());
				// 원래 있던 문제는 칸·규칙으로 비교해 넘친 칸을 줄이기 전에도 다른 안을 남긴다.
				if (CopyValidator.validate(changed, brief, ctx).stream().anyMatch(problem -> originalProblems.stream()
						.noneMatch(old -> old.card() == problem.card() && Objects.equals(old.slot(), problem.slot())
								&& old.rule() == problem.rule()))) continue;
				options.add(new CoverOption(raw.hook(), title, subtitle, raw.factIds()));
				if (options.size() == 7) break;
			}
		}
		return copy.withCoverOptions(options);
	}

}
