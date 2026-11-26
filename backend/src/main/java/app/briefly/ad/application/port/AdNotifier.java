package app.briefly.ad.application.port;

import java.util.UUID;

import app.briefly.shared.domain.UserId;

/** 광고 완성·실패를 알린다. */
public interface AdNotifier {

	void adDone(UserId user, UUID requestId, boolean autoPublished);

	void adFailed(UserId user, UUID requestId);
}
