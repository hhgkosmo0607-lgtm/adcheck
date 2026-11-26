package app.briefly.publishing.domain;

import java.time.OffsetDateTime;
import java.util.UUID;

public record Post(UUID id, UUID contentId, UUID igAccountId, Status status, String igMediaId, String permalink,
			String error, OffsetDateTime createdAt, OffsetDateTime publishedAt, OffsetDateTime scheduledAt) {
	public enum Status { QUEUED, PUBLISHED, FAILED }
}
