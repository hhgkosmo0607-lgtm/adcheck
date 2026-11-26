package app.briefly.ad.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.CopyNotice;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.photo.PhotoPlan;
import app.briefly.ad.domain.render.CardDesign;
import app.briefly.ad.domain.write.Plan;
import app.briefly.ad.domain.write.ReviewRound;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.LlmUsage;

/** 사용자별 광고 결과물·검수·버전 저장과 조회. */
public interface ContentStore {
	int nextVersion(UserId user, UUID requestId);

	void insert(UserId user, UUID id, UUID requestId, int version, Plan plan, CopyResult copy,
			List<String> cardPaths, List<LlmUsage> usage, long durationMs, PhotoPlan photoPlan, CardDesign design, List<CopyNotice> notices);

	void insert(UserId user, UUID id, UUID requestId, int version, Plan plan, CopyResult copy,
			List<String> cardPaths, List<LlmUsage> usage, long durationMs, PhotoPlan photoPlan, boolean knowledgeConfirmed,
			Content.Origin origin, String note, CardDesign design, List<CopyNotice> notices);

	void insertReview(UserId user, UUID contentId, ReviewRound r);

	List<ReviewRound> reviews(UserId user, UUID contentId);

	Optional<Content> find(UserId user, UUID id);

	List<Content> versions(UserId user, UUID requestId);

	Optional<Content> byVersion(UserId user, UUID requestId, int version);

	Optional<Content> latest(UserId user, UUID requestId);

	boolean confirmKnowledge(UserId user, UUID id);

}
