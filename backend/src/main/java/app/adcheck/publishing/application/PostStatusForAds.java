package app.adcheck.publishing.application;

import java.util.UUID;

import app.adcheck.ad.application.port.PostStatusReader;
import app.adcheck.publishing.application.port.PostStore;
import app.adcheck.shared.domain.UserId;
import app.adcheck.publishing.domain.Post;

/** 광고 목록과 버전별 게시 상태를 기존 기록에서 읽는다. */
public class PostStatusForAds implements PostStatusReader {

	private final PostStore posts;

	public PostStatusForAds(PostStore posts) {
		this.posts = posts;
	}

	@Override
	public boolean anyPublished(UserId user, UUID requestId) {
		return posts.anyPublished(user, requestId);
	}

	@Override
	public boolean isPublished(UserId user, UUID contentId) {
		return posts.forContent(user, contentId).stream().anyMatch(p -> p.status() == Post.Status.PUBLISHED);
	}
}
