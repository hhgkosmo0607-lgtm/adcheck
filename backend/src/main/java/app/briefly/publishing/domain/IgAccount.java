package app.briefly.publishing.domain;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** 브랜드에 연결된 인스타 계정. 토큰은 암호문으로만 들고 다니고, 화면에는 이름·사진만 보여준다. */
public record IgAccount(
		UUID id,
		UUID brandId,
		String igUserId,
		String username,
		String profilePictureUrl,
		String accountType,
		Nature nature,
		String tokenEncrypted,
		Integer keyVersion,
		String tokenLast4,
		List<String> scopes,
		OffsetDateTime expiresAt,
		Status status,
		/** 만들자마자 자동 게시 (검수 통과·확인할 문장 없음일 때만) */
		boolean autoPublish) {
	public IgAccount {
		scopes = scopes == null ? null : List.copyOf(scopes);
	}

	/** 계정 성격. PROMOTION(홍보·협찬)이면 광고 표시를 강제한다 (MVP 이후). */
	public enum Nature {
		OFFICIAL, PROMOTION
	}

	public enum Status {
		CONNECTED, NEEDS_REFRESH, EXPIRED, DISCONNECTED
	}

	/** 게시할 수 있는 상태인지. 만료일이 지났으면 상태값과 상관없이 막는다. */
	public boolean canPublish(OffsetDateTime now) {
		return (status == Status.CONNECTED || status == Status.NEEDS_REFRESH)
				&& (expiresAt == null || expiresAt.isAfter(now));
	}
}
