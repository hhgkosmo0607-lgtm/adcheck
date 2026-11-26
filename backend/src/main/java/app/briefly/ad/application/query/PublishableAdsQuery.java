package app.briefly.ad.application.query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import app.briefly.ad.application.api.PublishableAds;
import app.briefly.ad.application.port.AdRequestStore;
import app.briefly.ad.application.port.ContentStore;
import app.briefly.ad.domain.AdRequest;
import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.write.ReviewRound;
import app.briefly.shared.domain.UserId;

/** 게시 모듈에 요청·결과물·검수를 공개한다. */
public class PublishableAdsQuery implements PublishableAds {
	private final ContentStore contents;
	private final AdRequestStore requests;
	public PublishableAdsQuery(ContentStore contents, AdRequestStore requests) {
		this.contents = contents;
		this.requests = requests;
	}

	public Optional<Content> find(UserId user, UUID id) {
		return contents.find(user, id);
	}

	public Optional<AdRequest> request(UserId user, UUID id) {
		return requests.find(user, id);
	}

	public List<ReviewRound> reviews(UserId user, UUID id) {
		return contents.reviews(user, id);
	}
}
