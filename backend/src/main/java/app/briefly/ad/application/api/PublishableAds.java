package app.briefly.ad.application.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.briefly.ad.domain.AdRequest;
import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.write.ReviewRound;
import app.briefly.shared.domain.UserId;

/** 게시에 필요한 광고와 검수 기록의 공개 조회. */
public interface PublishableAds {
	Optional<Content> find(UserId user, UUID contentId);
	Optional<AdRequest> request(UserId user, UUID requestId);
	List<ReviewRound> reviews(UserId user, UUID contentId);
}
