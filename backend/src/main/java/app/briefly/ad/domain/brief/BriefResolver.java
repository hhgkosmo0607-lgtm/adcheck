package app.briefly.ad.domain.brief;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.briefly.ad.domain.AdSubject;
import app.briefly.ad.domain.BriefDraft;
import app.briefly.ad.domain.BriefField;
import app.briefly.ad.domain.BriefQuestion.Option;
import app.briefly.ad.domain.BriefQuestion;
import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.Goal;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.context.AdFact;
import app.briefly.ad.domain.look.CardStyle;

/**
 * 브리프 정규화 규칙 (설계서 7장). AI 호출 없이 코드로만 동작한다.
 * 원칙: 사실은 절대 추측하지 않고, 선택은 추천하되 확인받는다.
 */
public final class BriefResolver {

	private BriefResolver() {
	}

	/** AI가 뽑은 값을 초안에 넣는다. 추론한 값은 "(자동)"으로 표시하고, 확인 질문은 resolve가 만든다. */
	public static BriefDraft applyExtraction(BriefDraft draft, BriefExtraction ex, AdContext ctx) {
		var b = draft.toBuilder();
		if (ex.goal() != null && b.goal == null) {
			b.goal = ex.goal();
			b.autoFilled.add(BriefField.GOAL);
		}
		if (ex.template() != null && ex.template().autoSelectable() && b.template == null) {
			b.template = ex.template();
			b.autoFilled.add(BriefField.TEMPLATE);
		}
		if (ex.keyFactCode() != null && b.keyFactId == null) {
			ctx.fact(ex.keyFactCode()).ifPresent(f -> {
				b.keyFactId = f.code();
				b.keyMessage = f.content();
				b.autoFilled.add(BriefField.KEY_MESSAGE);
			});
		}
		if (ex.notes() != null && !ex.notes().isEmpty()) {
			b.notes.addAll(ex.notes().stream().filter(n -> n != null && !n.isBlank()).map(String::strip).toList());
		}
		return b.build();
	}

	/** 사용자가 버튼(또는 직접 입력)으로 답한 값을 넣는다. 답한 항목은 "(자동)" 표시를 뗀다. */
	public static BriefDraft applyAnswers(BriefDraft draft, Map<BriefField, String> answers, AdContext ctx) {
		var b = draft.toBuilder();
		answers.forEach((field, value) -> {
			if (value == null || value.isBlank()) return;
			String v = value.strip();
			switch (field) {
				case BRAND -> b.brandId = UUID.fromString(v);
				case GOAL -> b.goal = Goal.valueOf(v);
				case TEMPLATE -> b.template = TemplateType.valueOf(v);
				case KEY_MESSAGE -> {
					AdFact f = ctx.fact(v).orElseThrow(() -> new IllegalArgumentException("없는 사실 번호: " + v));
					b.keyFactId = f.code();
					b.keyMessage = f.content();
					b.evidence = new ArrayList<>();
				}
				case TARGET -> b.target = v;
				case TONE -> b.tone = v;
				case NOTES -> b.notes.add(v);
				case EVIDENCE -> {
					// 근거 직접 입력은 서비스 계층이 사실 목록에 저장한 뒤 ctx를 새로 만들어 resolve한다
				}
			}
			b.autoFilled.remove(field);
		});
		return b.build();
	}

	/** 빈 항목과 확인이 필요한 항목을 찾아 질문을 한 번에 모은다. */
	public static BriefDraft resolve(BriefDraft draft, AdContext ctx, LocalDate today) {
		draft = BriefAssembly.resolvePhotos(draft, ctx, today);
		var b = draft.toBuilder();
		b.questions.clear();

		// 목적: 추론했더라도 사용자가 버튼으로 확인할 때까지 묻는다 (틀리면 기획 전체가 틀어짐)
		if (b.goal == null || b.autoFilled.contains(BriefField.GOAL)) {
			b.questions.add(new BriefQuestion(BriefField.GOAL, "이번 광고의 목적은 무엇인가요?",
					Arrays.stream(Goal.values())
							.map(g -> new Option(g.name(), g.label(), g == b.goal)).toList(),
					false));
		}

		// 카드 틀: 목적에 맞는 2개를 추천
		if (b.template == null) {
			Goal basis = b.goal == null ? Goal.PURCHASE : b.goal;
			var recs = TemplateType.recommendFor(basis);
			var options = new ArrayList<Option>();
			for (int i = 0; i < recs.size(); i++) {
				TemplateType t = recs.get(i);
				options.add(new Option(t.name(), t.label() + " · " + t.whenToUse(), i == 0));
			}
			b.questions.add(new BriefQuestion(BriefField.TEMPLATE, "어떤 구성으로 만들까요?", options, false));
		}

		if (b.subject != null && b.subject.mode() == AdSubject.Mode.TOPIC) {
			b.keyFactId = "topic_01";
			b.keyMessage = b.subject.topic();
		}
		// 핵심 메시지: 사실 목록에서 고르게 한다
		if (b.keyFactId == null) {
			if (ctx.facts().isEmpty()) {
				b.questions.add(new BriefQuestion(BriefField.KEY_MESSAGE,
						"광고 제작 화면에서 제품의 장점을 하나 이상 적어주세요", List.of(), false));
			} else {
				// 근거가 있는 첫 장점을 추천으로 미리 골라 둔다 (근거 없는 장점을 고르면 근거를 한 번 더 묻게 된다)
				String recommended = ctx.facts().stream().filter(AdFact::hasEvidence).map(AdFact::code).findFirst()
						.orElse(null);
				b.questions.add(new BriefQuestion(BriefField.KEY_MESSAGE, "가장 강조할 메시지 하나를 골라주세요",
						ctx.facts().stream()
								.map(f -> new Option(f.code(), f.content() + (f.hasEvidence() ? "" : " (근거 필요)"),
										f.code().equals(recommended)))
								.toList(),
						false));
			}
		} else {
			// 근거: 핵심 메시지에 연결된 사실의 근거를 자동으로 붙인다. 없으면 진행하지 않는다.
			var fact = ctx.fact(b.keyFactId);
			if (fact.isEmpty()) {
				b.keyFactId = null;
				b.keyMessage = null;
				return resolve(b.build(), ctx, today);
			}
			// AI가 고른 장점에 근거가 없으면 근거가 있는 장점으로 바꿔 되묻기를 줄인다 (사용자가 직접 고른 장점은 그대로)
			if (!fact.get().hasEvidence() && b.autoFilled.contains(BriefField.KEY_MESSAGE)) {
				var proven = ctx.facts().stream().filter(AdFact::hasEvidence).findFirst();
				if (proven.isPresent()) {
					b.keyFactId = proven.get().code();
					b.keyMessage = proven.get().content();
					fact = proven;
				}
			}
			if (fact.get().hasEvidence()) {
				if (!b.evidence.contains(fact.get().code())) {
					b.evidence = new ArrayList<>(List.of(fact.get().code()));
					b.autoFilled.add(BriefField.EVIDENCE);
				}
			} else {
				b.evidence = new ArrayList<>();
				b.questions.add(new BriefQuestion(BriefField.EVIDENCE,
						"'" + fact.get().content() + "'은(는) 어디서 확인할 수 있나요? 근거가 있어야 광고에 쓸 수 있어요",
						evidenceOptions(b.genre), true));
			}
		}

		// 대상 항목을 보내지 않은 기존 요청만 저장된 기본값. 빈 입력은 조립 때 누구나로 정한다. 말투는 브랜드 기본값
		if (b.target == null) {
			b.target = ctx.target();
			b.autoFilled.add(BriefField.TARGET);
		}
		if (b.tone == null) {
			var tone = ctx.brand().tone();
			b.tone = tone == null ? null : tone.personality();
			b.autoFilled.add(BriefField.TONE);
		}
		if (b.questions.isEmpty()) b.look = b.look.withCardStyle(CardStyle.choose(b.look.cardStyle(), b.genre, b.tone, String.join(" ", b.notes), b.goal));
		return b.build();
	}

	/**
	 * 근거를 글로 쓰지 않고 고를 수 있게 하는 흔한 근거. 고른 값이 그대로 사실의 근거로 저장된다.
	 * 근거가 맞는지는 사용자 책임이고, 효능·성능 주장은 법규 검수(규칙·AI)가 따로 본다.
	 */
	public static List<Option> evidenceOptions(Genre genre) {
		var out = new ArrayList<Option>();
		if (genre == Genre.APP) out.add(new Option("서비스에서 직접 확인할 수 있는 기능", "서비스에서 직접 확인할 수 있는 기능", false));
		out.add(new Option("제품·포장에 표시된 정보", "제품·포장에 표시된 정보 (용량·소재·구성 등)", false));
		out.add(new Option("판매 페이지 상세 정보", "판매 페이지 상세 정보", false));
		out.add(new Option("자체 시험·측정 결과", "자체 시험·측정 결과", false));
		out.add(new Option("인증서·시험 성적서", "인증서·시험 성적서", false));
		return out;
	}
}
