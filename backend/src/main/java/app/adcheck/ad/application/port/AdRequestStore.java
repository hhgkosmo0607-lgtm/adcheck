package app.adcheck.ad.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.shared.domain.UserId;

/** 사용자별 광고 요청 저장과 조회. */
public interface AdRequestStore {
	UUID insert(UserId user, String rawText, BriefDraft draft, AdRequest.Phase phase);

	void update(UserId user, UUID id, BriefDraft draft, AdRequest.Phase phase);

	Optional<AdRequest> find(UserId user, UUID id);

	List<AdRequest> list(UserId user, int limit);

}
