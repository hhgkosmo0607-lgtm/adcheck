package app.briefly.ad.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

/** 제작 요청. 원문과 정규화 중인 브리프. */
public record AdRequest(UUID id, UUID brandId, UUID productId, String rawText, BriefDraft brief, Phase phase, OffsetDateTime createdAt) {

	/** NEEDS_INPUT: 되묻기 답을 기다림 (크레딧도 안 씀). SUBMITTED: 브리프 완성, 이후 상태는 작업이 가진다. */
	public enum Phase {
		NEEDS_INPUT, SUBMITTED
	}
}
