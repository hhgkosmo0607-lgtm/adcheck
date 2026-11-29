package app.adcheck.ad.domain;

import java.time.OffsetDateTime;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.List;
import java.util.UUID;

import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.write.Plan;
import app.adcheck.shared.domain.ai.LlmUsage;

/**
 * 제작 결과 한 버전. 다시 만들기·문장 고치기·되돌리기마다 version이 올라간다 (이전 버전은 지우지 않는다).
 *
 * @param origin 이 버전이 생긴 방법
 * @param note   버전 기록에 보여줄 한 줄 (예: "2번 카드 · 더 짧게")
 * @param design AI가 짠 카드 디자인. 기본 틀(card.css)로 그렸으면 null
 * @param notices 자동 검사를 끝까지 통과하지 못해 코드가 정리한 곳. 결과 화면에 안내한다
 */
public record Content(UUID id, UUID requestId, int version, Plan plan, CopyResult copy, List<String> cardPaths,
		boolean knowledgeConfirmed, List<LlmUsage> usage, Long durationMs, PhotoPlan photoPlan, Origin origin,
		String note, CardDesign design, OffsetDateTime createdAt, List<CopyNotice> notices) {

	public Content {
		cardPaths = cardPaths == null ? null : List.copyOf(cardPaths);
		usage = usage == null ? null : List.copyOf(usage);

		notices = notices == null ? List.of() : List.copyOf(notices);
	}

	public Content(UUID id, UUID requestId, int version, Plan plan, CopyResult copy, List<String> cardPaths,
			boolean knowledgeConfirmed, List<LlmUsage> usage, Long durationMs, PhotoPlan photoPlan, Origin origin,
			String note, CardDesign design, OffsetDateTime createdAt) {
		this(id, requestId, version, plan, copy, cardPaths, knowledgeConfirmed, usage, durationMs, photoPlan, origin, note, design,
				createdAt, List.of());
	}

	/** 법규 검수에 걸린 표현을 코드가 빼거나 바꾼 곳이 있어 사용자가 확인해야 하는지 */
	public boolean needsCheck() {
		return notices.stream().anyMatch(n -> n.kind().blocksAutoPublish());
	}

	/** 비용 정보가 없는 옛 결과는 null로 유지한다. */
	public BigDecimal totalCostUsd() {
		return usage == null ? null : usage.stream().map(LlmUsage::costUsd)
				.filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/** 인스타 캐러셀의 양 끝 장수도 포함한다. */
	public boolean hasPublishableCardCount() {
		return cardPaths.size() >= 2 && cardPaths.size() <= TemplateType.MAX_CARDS;
	}

	public enum Origin {
		/** 처음 만들기·다시 만들기 */
		GENERATE,
		/** 직접 고침 */
		EDIT,
		/** AI로 카드 하나 다시 씀 */
		REWRITE,
		/** 이전 버전으로 되돌림 */
		RESTORE,
		/** 카드 사진을 바꿈 */
		PHOTO
	}
}
