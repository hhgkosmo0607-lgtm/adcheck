package app.adcheck.ad.application.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyNotice;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.render.CardDesign;
import app.adcheck.ad.domain.write.Plan;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.LlmUsage;

/** 사용자별 광고 결과물·검수·버전 저장과 조회. */
public interface ContentStore {
	int nextVersion(UserId user, UUID requestId);

	void insert(UserId user, UUID id, UUID requestId, int version, Plan plan, CopyResult copy,
			List<String> cardPaths, List<LlmUsage> usage, long durationMs, PhotoPlan photoPlan, CardDesign design, List<CopyNotice> notices);

	void insert(UserId user, UUID id, UUID requestId, int version, Plan plan, CopyResult copy,
			List<String> cardPaths, List<LlmUsage> usage, long durationMs, PhotoPlan photoPlan, boolean knowledgeConfirmed,
			Content.Origin origin, String note, CardDesign design, List<CopyNotice> notices);

	void insertReview(UserId user, UUID contentId, ReviewRound r);

	/** 결과물을 만든 작업을 적는다 */
	void linkJob(UserId user, UUID contentId, UUID jobId);

	/** 그 작업이 이미 만든 결과물 (작업이 다시 돌 때 새로 만들지 않으려고) */
	Optional<Content> madeBy(UserId user, UUID jobId);

	List<ReviewRound> reviews(UserId user, UUID contentId);

	Optional<Content> find(UserId user, UUID id);

	List<Content> versions(UserId user, UUID requestId);

	Optional<Content> byVersion(UserId user, UUID requestId, int version);

	Optional<Content> latest(UserId user, UUID requestId);

	boolean confirmKnowledge(UserId user, UUID id);

}
