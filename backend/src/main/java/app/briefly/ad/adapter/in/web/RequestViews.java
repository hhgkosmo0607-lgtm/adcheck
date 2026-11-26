package app.briefly.ad.adapter.in.web;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import app.briefly.ad.adapter.ProblemJson;
import app.briefly.ad.domain.AdSubject;
import app.briefly.ad.domain.BriefDraft;
import app.briefly.ad.domain.BriefField;
import app.briefly.ad.domain.BriefQuestion;
import app.briefly.ad.domain.CardRole;
import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.CopyNotice;
import app.briefly.ad.domain.Genre;
import app.briefly.ad.domain.Goal;
import app.briefly.ad.domain.JobStage;
import app.briefly.ad.domain.MixedLayout;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.look.Look;
import app.briefly.ad.domain.photo.PhotoPlan;
import app.briefly.ad.domain.write.ReviewRound;

/** 화면용 응답 모양. */
public final class RequestViews {

	private RequestViews() {
	}

	/** status: NEEDS_INPUT(답 기다림) / QUEUED / RUNNING / DONE / FAILED */
	public record RequestView(
			UUID id,
			String rawText,
			UUID brandId,
			UUID productId,
			String productName,
			String status,
			JobStage stage,
			String error,
			BriefView brief,
			String evidenceText,
			ContentView content,
			OffsetDateTime createdAt) {
	}

	/** @param published 최근 결과물이 인스타에 게시됐는지 */
	public record RequestSummary(UUID id, String rawText, UUID brandId, UUID productId, String productName, String status,
			boolean published, String thumbnailUrl,
			OffsetDateTime createdAt) {
	}

	/**
	 * @param photoId 이 카드에 들어간 사진 ID (사진 바꾸기). 글만 있는 카드는 null
	 * @param limits  칸 이름 → 최대 글자 수 (문장 고치기 화면의 글자 수 표시)
	 */
	public record CardView(int index, CardRole role, String imageUrl, UUID photoId, List<SlotCopy> slots,
			Map<String, Integer> limits) {
	}

	/**
	 * 사진 고르기 결과.
	 *
	 * @param byAi     AI가 사진을 보고 골랐는지 (false면 사진 종류 표시대로)
	 * @param used     카드에 들어간 사진 수
	 * @param excluded AI가 뺀 사진과 이유
	 */
	public record PhotoNote(boolean byAi, int used, List<PhotoPlan.Excluded> excluded) {
	}

	/** 일반 지식 문장. 사용자가 확인해야 게시할 수 있다. */
	public record KnowledgeLine(int card, String slot, String text) {
	}

	/** 표지 다른 안의 화면 표시 값. */
	public record CoverOptionView(String hook, String title, String subtitle) {
	}

	/**
	 * @param latest  지금 보이는(가장 최근) 버전인지
	 * @param notices 자동 검사를 끝까지 통과하지 못해 코드가 정리한 곳 (자동으로 고친 곳·뺀 카드·확인이 필요한 곳)
	 */
	public record ContentView(
			UUID id,
			int version,
			boolean latest,
			Content.Origin origin,
			String note,
			List<CardView> cards,
			String caption,
			List<String> hashtags,
			List<CoverOptionView> coverOptions,
			List<KnowledgeLine> generalKnowledge,
			boolean knowledgeConfirmed,
			List<ReviewView> reviews,
			PhotoNote photos,
			BigDecimal costUsd,
			Long durationMs,
			OffsetDateTime createdAt,
			List<CopyNotice> notices) {
	}

	/** 버전 기록 한 줄. @param published 이 버전을 인스타에 게시했는지 */
	public record VersionSummary(UUID id, int version, Content.Origin origin, String note, String thumbnailUrl,
			boolean published, OffsetDateTime createdAt) {
	}
	@Schema(name = "ReviewRound")
	public record ReviewView(int round, boolean passed, List<ProblemJson> issues) {
		public static ReviewView of(ReviewRound review) {
			return new ReviewView(review.round(), review.passed(), review.issues() == null ? null
					: review.issues().stream().map(ProblemJson::of).toList());
		}
	}

	/** 장수 조절의 저장 값은 내부에서만 쓰며 화면 규격은 그대로 유지한다. */
	@Schema(name = "BriefDraft")
	public record BriefView(UUID brandId, UUID productId, Goal goal, TemplateType template, String keyMessage,
			String keyFactId, List<String> evidence, String target, String tone, List<String> notes, Look look,
			Genre genre, Integer cardCount, Set<BriefField> autoFilled, List<BriefQuestion> questions,
			AdSubject subject, MixedLayout mixedLayout, boolean complete) {
		public static BriefView of(BriefDraft draft) {
			return draft == null ? null : new BriefView(draft.brandId(), draft.productId(), draft.goal(), draft.template(),
					draft.keyMessage(), draft.keyFactId(), draft.evidence(), draft.target(), draft.tone(), draft.notes(), draft.look(),
					draft.genre(), draft.cardCount(), draft.autoFilled(), draft.questions(), draft.subject(), draft.mixedLayout(), draft.isComplete());
		}
	}

}
