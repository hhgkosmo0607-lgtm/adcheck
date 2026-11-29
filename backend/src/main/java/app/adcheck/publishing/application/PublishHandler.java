package app.adcheck.publishing.application;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import app.adcheck.publishing.application.PublishText;
import app.adcheck.publishing.application.port.CardImageLinks;
import app.adcheck.publishing.application.port.IgAccountStore;
import app.adcheck.publishing.application.port.InstagramException;
import app.adcheck.publishing.application.port.InstagramGateway;
import app.adcheck.publishing.application.port.PostNotifier;
import app.adcheck.publishing.application.port.PostStore;
import app.adcheck.publishing.domain.IgAccount;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;

/** 게시 작업. 실행 직전에 연결 상태와 짝을 다시 확인한다. */
public class PublishHandler {

	static final Duration DEFER_DELAY = Duration.ofHours(1);
	/** 한 시간씩 하루 넘게 미뤄도 안 되면 실패로 알린다 */
	static final int MAX_DEFERRALS = 26;

	public static final String UNKNOWN_RESULT ="게시 결과를 확인하지 못했습니다. 인스타 계정에 올라갔는지 확인한 뒤, 없으면 다시 게시해주세요";

	private final PublishService publishService;
	private final InstagramService instagram;
	private final InstagramGateway client;
	private final IgAccountStore accounts;
	private final PostStore posts;
	private final CardImageLinks signedUrls;

	private final PostNotifier notifier;

	public PublishHandler(PublishService publishService, InstagramService instagram, InstagramGateway client,
			IgAccountStore accounts, PostStore posts, CardImageLinks signedUrls,
			PostNotifier notifier) {
		this.publishService = publishService;
		this.instagram = instagram;
		this.client = client;
		this.accounts = accounts;
		this.posts = posts;
		this.signedUrls = signedUrls;
		this.notifier = notifier;
	}

	public sealed interface Result {
		record Success(UUID postId, String mediaId) implements Result {}
		record Deferred(String reason, Duration delay) implements Result {}
		record Failed(String reason) implements Result {}
	}

	public void onFailed(UserId user, UUID requestId, UUID postId, String reason) {
		if (postId != null) posts.failed(user, postId, reason);
		notifier.postFailed(user, requestId);
	}

	public Result handle(UserId user, UUID requestId, UUID postId, UUID contentId, UUID igAccountId, int deferrals) {

		PublishService.Checked c;
		try {
			c = publishService.check(user, contentId, igAccountId);
		} catch (ConflictException e) {
			posts.failed(user, postId, e.getMessage());
			return new Result.Failed(e.getMessage());
		}
		IgAccount acc = c.account();
		// 인스타가 이미지를 가져갈 수 있게 잠깐 열리는 주소
		var urls = c.content().cardPaths().stream().map(path -> signedUrls.publicUrl(path, Duration.ofHours(1))).toList();
		String caption = PublishText.caption(c.content(), acc.nature());
		Instant startedAt = Instant.now().minusSeconds(60);
		String token = null;
		try {
			token = instagram.token(acc);
			String mediaId = client.publishCarousel(acc.igUserId(), token, urls, caption, PublishText.altTexts(c.content()));
			String permalink = null;
			try {
				permalink = client.permalink(mediaId, token);
			} catch (InstagramException ignored) {
				// 게시는 끝났으므로 주소를 못 받아도 성공으로 본다
			}
			return done(user, requestId, postId, acc, mediaId, permalink);
		} catch (InstagramException e) {
			// 결과가 애매한 오류(활동 제한·연결 끊김·알 수 없음)는 인스타에 이미 올라갔을 수 있다: 실패·재시도 전에 먼저 확인한다
			if (token != null && (e.kind() == InstagramException.Kind.RESTRICTED || e.kind() == InstagramException.Kind.NETWORK
					|| e.kind() == InstagramException.Kind.OTHER)) {
				var found = alreadyPosted(acc, token, caption, startedAt);
				if (found.isPresent()) return done(user, requestId, postId, acc, found.get().mediaId(), found.get().permalink());
			}
			if (e.kind() == InstagramException.Kind.AUTH || e.kind() == InstagramException.Kind.PERMISSION) {
				accounts.setStatus(user, acc.id(), IgAccount.Status.EXPIRED);
				accounts.event(user, acc.id(), "ERROR", e.kind().name());
			}
			// 한도 오류는 게시 전 단계에서 난다(올라가지 않음). 인스타 한도는 지난 24시간 기준이라 한 시간마다 다시 시도한다.
			if (e.kind() == InstagramException.Kind.RATE_LIMIT && deferrals < MAX_DEFERRALS) {
				String note = "인스타 하루 게시 한도에 걸렸습니다. 자동으로 다시 게시합니다";
				posts.deferred(user, postId, note, OffsetDateTime.now().plus(DEFER_DELAY));
				return new Result.Deferred(note, DEFER_DELAY);
			}
			String msg = switch (e.kind()) {
				case RATE_LIMIT -> "인스타 하루 게시 한도가 풀리지 않았습니다. 내일 다시 게시해주세요";
				case NETWORK -> UNKNOWN_RESULT;
				default -> e.getMessage();
			};
			posts.failed(user, postId, msg);
			return new Result.Failed(msg);
		} catch (RuntimeException e) {
			// 게시 도중 예상하지 못한 오류: 인스타에 이미 올라갔을 수 있다
			if (token != null) {
				var found = alreadyPosted(acc, token, caption, startedAt);
				if (found.isPresent()) return done(user, requestId, postId, acc, found.get().mediaId(), found.get().permalink());
			}
			posts.failed(user, postId, UNKNOWN_RESULT);
			throw e;
		}
	}

	/** 같은 캡션의 게시물이 방금 올라갔는지. 확인하다 실패하면 모른다(없음)로 본다 */
	private Optional<InstagramGateway.RecentPost> alreadyPosted(IgAccount acc, String token, String caption,
			Instant since) {
		try {
			return client.findRecentPost(acc.igUserId(), token, caption, since);
		} catch (RuntimeException e) {
			return Optional.empty();
		}
	}

	private Result done(UserId user, UUID requestId, UUID postId, IgAccount acc, String mediaId, String permalink) {
		posts.published(user, postId, mediaId, permalink);
		accounts.markUsed(user, acc.id());
		accounts.event(user, acc.id(), "USED", "post " + postId);
		notifier.postDone(user, requestId);
		return new Result.Success(postId, mediaId);
	}
}
