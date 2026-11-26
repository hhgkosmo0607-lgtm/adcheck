package app.briefly.ad.application.port;

import java.util.List;
import app.briefly.ad.domain.Brief;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.check.Problem;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.ad.domain.write.Plan;
import app.briefly.ad.domain.write.CoverCandidate;

/** 카피 AI 계약. 값 해석은 구현이 맡고, 응답은 해석한 값과 사용량을 함께 돌려준다. */
public interface CopyAi {
	/** 다음 호출에 그대로 돌려줄 문맥. 애플리케이션은 내용을 읽지 않는다. */
	record Planned(Plan plan, String context) {}
	AiReply<Planned> plan(Brief brief, AdContext ctx);
	AiReply<CopyResult> copy(Brief brief, AdContext ctx, String context, List<String> feedback);
    /** 기존 구현은 원래 카피를 그대로 사용한다. 후보는 저장·API 규격에 넣지 않는다. */
    record Draft(CopyResult copy, List<CoverCandidate> candidates) {
        public Draft { candidates = candidates == null ? List.of() : List.copyOf(candidates); }
    }
    default AiReply<Draft> draft(Brief brief, AdContext ctx, String context, List<String> feedback) {
        var reply = copy(brief, ctx, context, feedback);
        return new AiReply<>(new Draft(reply.value(), List.of()), reply.usages());
    }
    default AiReply<List<Problem>> reviewCovers(Brief brief, AdContext ctx, CopyResult covers) {
        return review(brief, ctx, covers);
    }
	AiReply<List<Problem>> review(Brief brief, AdContext ctx, CopyResult copy);
	AiReply<CardCopy> rewrite(Brief brief, AdContext ctx, CopyResult copy, int card, String role, String instruction,
			List<String> feedback);
	AiReply<CopyChanges> fix(Brief brief, AdContext ctx, CopyResult copy, List<String> lines, List<String> avoid);
	AiReply<List<SlotChange>> shorten(List<String> lines);

	/** 칸별 수정과 선택적인 캡션·해시태그 수정. 적용할 범위는 유스케이스가 정한다. */
	record CopyChanges(List<SlotChange> slots, String caption, List<String> hashtags) {
		public CopyChanges { slots = slots == null ? List.of() : List.copyOf(slots); }
	}

	record SlotChange(int card, String slot, String text, List<String> factIds) {}
}
