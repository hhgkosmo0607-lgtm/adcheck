package app.adcheck.ad.adapter.out.ai;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.application.port.AiReply;
import app.adcheck.ad.application.port.CopyAi;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.CoverOption;
import app.adcheck.ad.domain.SlotCopy;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.write.CoverCandidate;
import app.adcheck.ad.domain.write.Plan;
import app.adcheck.platform.ai.AiUsages;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.ai.LlmJson;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.shared.domain.ai.LlmUsage;


/** 지시문 조립·AI 호출·응답 해석. */
public class PromptCopyAi implements CopyAi {
	private final LlmClient llm;
	private final PromptAssembler prompts;
	private final JsonMapper mapper;
	public PromptCopyAi(LlmClient llm, PromptAssembler prompts, JsonMapper mapper) {
		this.llm = llm;
		this.prompts = prompts;
		this.mapper = mapper;
	}
	public AiReply<Planned> plan(Brief brief, AdContext ctx) {
		return reply(usages -> plan(brief, ctx, usages));
	}
	public AiReply<CopyResult> copy(Brief brief, AdContext ctx, String context, List<String> feedback) {
		return reply(usages -> copy(brief, ctx, context, feedback, usages));
	}
    @Override
    public AiReply<Draft> draft(Brief brief, AdContext ctx, String context, List<String> feedback) {
        return reply(usages -> {
            var res = call(prompts.copy(brief, ctx, context, feedback), usages);
            try {
                var root = LlmJson.parse(mapper, res.text(), JsonNode.class);
                var candidates = new ArrayList<CoverCandidate>();
                var nodes = root.get("coverCandidates");
                if (nodes != null && nodes.isArray()) {
                    for (JsonNode node : nodes) {
                        if (candidates.size() == 8) break;
                        try {
                            if (!node.isObject()) continue;
                            if (List.of("stopping", "specificity", "truth", "relevance").stream()
                                    .anyMatch(key -> !node.has(key) || !node.get(key).isIntegralNumber())) continue;
                            candidates.add(mapper.treeToValue(node, CoverCandidate.class));
                        }
                        catch (RuntimeException ignored) { /* 잘못된 후보만 버린다 */ }
                    }
                }
                return new Draft(parseCopy(res.text()), candidates);
            } catch (LlmException e) { throw new AiFailure.BadAnswer(e); }
        });
    }
    @Override
    public AiReply<List<Problem>> reviewCovers(Brief brief, AdContext ctx, CopyResult covers) {
        return reply(usages -> issues(parse(call(prompts.reviewCovers(brief, ctx,
                mapper.writeValueAsString(covers)), usages), ReviewDto.class)));
    }
	public AiReply<List<Problem>> review(Brief brief, AdContext ctx, CopyResult copy) {
		return reply(usages -> review(brief, ctx, copy, usages));
	}
	public AiReply<CardCopy> rewrite(Brief brief, AdContext ctx, CopyResult copy, int card, String role, String instruction,
			List<String> feedback) {
		return reply(usages -> rewrite(brief, ctx, copy, card, role, instruction, feedback, usages));
	}
	public AiReply<CopyChanges> fix(Brief brief, AdContext ctx, CopyResult copy, List<String> lines, List<String> avoid) {
		return reply(usages -> fix(brief, ctx, copy, lines, avoid, usages));
	}
	public AiReply<List<SlotChange>> shorten(List<String> lines) {
		return reply(usages -> shorten(lines, usages));
	}
	private <T> AiReply<T> reply(java.util.function.Function<List<LlmUsage>, T> action) {
		List<LlmUsage> usages = new ArrayList<>();
		try { return new AiReply<>(action.apply(usages), usages); }
		catch (AiFailure e) { throw e.withUsages(usages); }
	}
	private record ReviewDto(List<IssueDto> issues) {
	}

	/** card는 숫자가 정석이지만 AI가 캡션·해시태그 문제에 "caption"처럼 글자를 쓰기도 해서 문자열로 받는다 */
	private record IssueDto(String card, String slot, String text, String rule, String reason, String suggestion) {

		int cardNumber() {
			if (card == null) return 0;
			try {
				return Math.max(0, Integer.parseInt(card.strip()));
			} catch (NumberFormatException e) {
				return 0;
			}
		}

		/** 숫자가 아닌 card 값("caption", "hashtags")은 칸 이름으로 쓴다 */
		String slotName() {
			if (slot != null && !slot.isBlank()) return slot;
			return card != null && cardNumber() == 0 && !card.isBlank() ? card.strip() : null;
		}
	}

	private record CardDto(Integer index, List<SlotDto> slots, List<CardDto> cards) {
	}

	private record SlotDto(String name, String text, List<String> factIds, Boolean generalKnowledge) {
		SlotCopy toSlot() {
			return new SlotCopy(name, text, factIds, Boolean.TRUE.equals(generalKnowledge));
		}
	}

	private record PlanDto(String angle, String hook, List<Plan.PlanCard> cards) {}
	private Planned plan(Brief brief, AdContext ctx, List<LlmUsage> usages) {
		var res = call(prompts.plan(brief, ctx), usages);
		String context;
		try { context = LlmJson.extract(res.text()); } catch (LlmException e) { throw new AiFailure.BadAnswer(e); }
		Plan plan;
		try {
			var dto = mapper.readValue(context, PlanDto.class);
			plan = new Plan(dto.angle(), dto.hook(), dto.cards() == null ? List.of() : dto.cards());
		} catch (RuntimeException e) { plan = new Plan(null, null, List.of()); }
		return new Planned(plan, context);
	}
	private CopyResult copy(Brief brief, AdContext ctx, String context, List<String> feedback, List<LlmUsage> usages) {
		var res = call(prompts.copy(brief, ctx, context, feedback), usages);
		try { return parseCopy(res.text()); } catch (LlmException e) { throw new AiFailure.BadAnswer(e); }
	}
	private List<Problem> review(Brief brief, AdContext ctx, CopyResult copy, List<LlmUsage> usages) {
		var dto = parse(call(prompts.review(brief, ctx, mapper.writeValueAsString(
				new CopyResult(copy.template(), copy.cards(), copy.caption(), copy.hashtags()))), usages), ReviewDto.class);
        return issues(dto);
    }
    private List<Problem> issues(ReviewDto dto) {
		if (dto.issues() == null) return List.of();
		return dto.issues().stream().map(i -> Problem.compliance(i.cardNumber(),
				i.slotName(), i.text(), i.rule() == null ? "법규 검수" : i.rule(), i.reason(), i.suggestion())).toList();
	}
	private CardCopy rewrite(Brief brief, AdContext ctx, CopyResult copy, int card, String role, String instruction,
			List<String> feedback, List<LlmUsage> usages) {
		var dto = parse(call(prompts.rewrite(brief, ctx, mapper.writeValueAsString(copy), card, role, instruction, feedback), usages), CardDto.class);
		// 카드 하나 대신 전체 카피가 오면 요청한 카드만 꺼낸다.
		if (dto.cards() != null) {
			dto = dto.cards().stream().filter(c -> c.index() != null && c.index() == card).findFirst().orElse(null);
		}
		if (dto == null || dto.slots() == null) throw new AiFailure.BadAnswer(new IllegalArgumentException("고친 카드가 없습니다"));
		var old = copy.cards().get(card - 1);
		return new CardCopy(card, old.role(), old.photoKind(), dto.slots().stream().map(SlotDto::toSlot).toList());
	}
	private CopyChanges fix(Brief brief, AdContext ctx, CopyResult copy, List<String> lines, List<String> avoid, List<LlmUsage> usages) {
		var dto = parse(call(prompts.fix(brief, ctx, mapper.writeValueAsString(copy), lines, avoid), usages), FixDto.class);
		return new CopyChanges(changes(dto.items()), dto.caption(), dto.hashtags());
	}
	private List<SlotChange> shorten(List<String> lines, List<LlmUsage> usages) {
		var dto = parse(call(prompts.shorten(lines), usages), ShortDto.class);
		return dto.items() == null ? null : changes(dto.items());
	}
	private record FixDto(List<ChangeDto> items, String caption, List<String> hashtags) {}
	private record ShortDto(List<ChangeDto> items) {}
	private record ChangeDto(Integer card, String slot, String text, List<String> factIds) {}
	private static List<SlotChange> changes(List<ChangeDto> items) {
		if (items == null) return List.of();
		return items.stream().filter(i -> i.card() != null)
				.map(i -> new SlotChange(i.card(), i.slot(), i.text(), i.factIds())).toList();
	}

	private <T> T parse(LlmResult res, Class<T> type) {
		try { return LlmJson.parse(mapper, res.text(), type); }
		catch (LlmException e) { throw new AiFailure.BadAnswer(e); }
	}
	/** 다른 안의 형식 오류는 본문 카피의 재시도 사유가 되지 않는다. */
	private record CopyDto(TemplateType template, List<CardCopy> cards, String caption, List<String> hashtags,
			JsonNode coverOptions) {
	}

	private CopyResult parseCopy(String text) {
		CopyDto dto = LlmJson.parse(mapper, text, CopyDto.class);
		List<CoverOption> options = new ArrayList<>();
		if (dto.coverOptions() != null && dto.coverOptions().isArray()) {
			for (JsonNode node : dto.coverOptions()) {
				try {
					CoverOption option = mapper.treeToValue(node, CoverOption.class);
					if (option != null) options.add(option);
				} catch (RuntimeException ignored) {
					// 쓸 수 없는 다른 안만 버린다
				}
			}
		}
		return new CopyResult(dto.template(), dto.cards(), dto.caption(), dto.hashtags(), options);
	}

	private LlmResult call(LlmCall c, List<LlmUsage> usages) {
		LlmResult r;
		// 실패한 시도도 usages에 남는다 (reply가 AiFailure에 붙인다)
		try { r = AiUsages.call(llm, c, usages); } catch (LlmException e) { throw new AiFailure(e); }
		return r;
	}
}
