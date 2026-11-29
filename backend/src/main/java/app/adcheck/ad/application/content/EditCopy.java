package app.adcheck.ad.application.content;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import app.adcheck.ad.application.write.CopyEngine;
import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.domain.CardCopy;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.write.CopyEdit;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.BadRequestException;

/** 직접 고친 문장을 검사하고 확인 결과 또는 새 버전을 돌려준다. */
public class EditCopy {
	private final ContentVersions versions;
	private final CopyEngine engine;

	public EditCopy(ContentVersions versions, CopyEngine engine) {
		this.versions = versions;
		this.engine = engine;
	}

	/** 카드별로 고친 칸. 보내지 않은 칸은 유지한다. */
	public record CardEdit(int index, Map<String, String> slots) {
	}

	/** caption·hashtags가 null이면 유지. acceptWarnings는 경고 확인, coverOption은 표지 다른 안 번호다. */
	public record Edit(List<CardEdit> cards, String caption, List<String> hashtags, Boolean acceptWarnings,
			Integer coverOption) {
		public Edit(List<CardEdit> cards, String caption, List<String> hashtags, Boolean acceptWarnings) {
			this(cards, caption, hashtags, acceptWarnings, null);
		}
	}

	public EditResult edit(UserId user, UUID contentId, Edit in) {
		Content prev = versions.find(user, contentId);
		ContentVersions.Source src = versions.source(user, prev);
		CopyResult edited = apply(prev.copy(), in);
		if (edited.equals(prev.copy())) throw new BadRequestException("바뀐 문장이 없습니다");

		CopyEngine.EditCheck check;
		try { check = engine.checkEdit(src.brief(), src.ctx(), edited, prev.copy()); }
		catch (AiFailure e) { versions.recordFailed(user, prev, e.usages()); throw e; }
		if (!check.hard().isEmpty()) {
			versions.recordFailed(user, prev, check.usages());
			return new EditResult.Rejected("규칙에 맞지 않는 문장이 있어 저장하지 못했습니다", check.hard(), List.of());
		}
		if (!check.warnings().isEmpty() && !Boolean.TRUE.equals(in.acceptWarnings())) {
			versions.recordFailed(user, prev, check.usages());
			return new EditResult.NeedsConfirmation("확인이 필요한 문장이 있습니다", List.of(), check.warnings());
		}
		// 경고를 보고도 저장했으면 통과하지 않은 검수로 남긴다 (화면에서 "확인 후 저장"으로 표시)
		var review = new ReviewRound(1, check.warnings().isEmpty(), check.warnings());
		return versions.save(user, prev, src, edited, List.of(review), check.usages(), Content.Origin.EDIT, changes(prev.copy(), edited),
				prev.photoPlan());
	}

	static String changes(CopyResult before, CopyResult after) {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < after.cards().size() && i < before.cards().size(); i++) {
			CardCopy a = after.cards().get(i), b = before.cards().get(i);
			List<String> slots = a.slots().stream().filter(s -> !Objects.equals(s.text(), b.text(s.name())))
					.map(s -> SLOT_LABEL.getOrDefault(s.name(), s.name())).toList();
			if (!slots.isEmpty()) out.add(a.index() + "번 카드 " + String.join("·", slots));
		}
		if (!Objects.equals(before.caption(), after.caption())) out.add("캡션");
		if (!before.hashtags().equals(after.hashtags())) out.add("해시태그");
		return "직접 고침 · " + String.join(", ", out);
	}

	private static final Map<String, String> SLOT_LABEL = Map.of("title", "제목", "subtitle", "부제", "body", "본문");
	static CopyResult apply(CopyResult copy, Edit in) {
		var cards = in.cards() == null ? null : in.cards().stream()
				.map(e -> new CopyEdit.CardEdit(e.index(), e.slots())).toList();
		try {
			return new CopyEdit(cards, in.caption(), in.hashtags(), in.coverOption()).apply(copy);
		} catch (IllegalArgumentException e) {
			throw new BadRequestException(e.getMessage());
		}
	}
}
