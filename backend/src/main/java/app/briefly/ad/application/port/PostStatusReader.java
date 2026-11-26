package app.briefly.ad.application.port;

import java.util.UUID;

import app.briefly.shared.domain.UserId;

/** 요청과 결과물의 게시 여부를 읽는다. */
public interface PostStatusReader {

	boolean anyPublished(UserId user, UUID requestId);

	boolean isPublished(UserId user, UUID contentId);
}
