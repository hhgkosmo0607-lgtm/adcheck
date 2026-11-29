package app.adcheck.ad.application.content;

import java.util.UUID;

import app.adcheck.ad.application.write.CopyEngine;
import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.write.EngineFailure;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;

/** 카드 한 장의 문장을 다시 쓴다. */
public class RewriteCard {
	private final ContentVersions versions;
	private final CopyEngine engine;

	public RewriteCard(ContentVersions versions, CopyEngine engine) {
		this.versions = versions;
		this.engine = engine;
	}

	public Saved rewrite(UserId user, UUID contentId, int card, String instruction) {
		Content prev = versions.find(user, contentId);
		ContentVersions.Source src = versions.source(user, prev);
		if (card < 1 || card > prev.copy().cards().size()) throw new BadRequestException("없는 카드: " + card);
		if (prev.copy().cards().get(card - 1).slots().isEmpty()) throw new BadRequestException("사진 카드는 글이 없어 다시 쓸 수 없어요");
		if (!prev.copy().template().writesCardCopy()) throw new BadRequestException("사진만 구성의 표지는 직접 고쳐주세요");
		if (instruction != null && instruction.length() > 200) throw new BadRequestException("요청은 200자 이내로 적어주세요");
		CopyEngine.Rewrite r;
		try { r = engine.rewriteCard(src.brief(), src.ctx(), prev.copy(), card, instruction); }
		catch (EngineFailure e) { versions.recordFailed(user, prev, e.usages()); throw e; }
		catch (AiFailure e) { versions.recordFailed(user, prev, e.usages()); throw e; }
		String ask = instruction == null || instruction.isBlank() ? "다시 쓰기" : instruction.strip();
		return versions.save(user, prev, src, r.copy(), r.reviews(), r.usages(), Content.Origin.REWRITE,
				card + "번 카드 · " + (ask.length() > 40 ? ask.substring(0, 40) + "…" : ask), prev.photoPlan());
	}
}
