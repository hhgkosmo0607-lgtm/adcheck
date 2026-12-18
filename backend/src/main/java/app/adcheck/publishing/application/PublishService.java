package app.adcheck.publishing.application;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.adcheck.ad.application.api.PublishableAds;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.ad.domain.Content;
import app.adcheck.publishing.application.port.IgAccountStore;
import app.adcheck.publishing.application.port.PostStore;
import app.adcheck.publishing.domain.IgAccount;
import app.adcheck.publishing.domain.Post;
import app.adcheck.shared.application.port.JobScheduler;
import app.adcheck.shared.application.port.UnitOfWork;
import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;

/**
	* 게시 전 확인. 화면에서 요청할 때와 작업 처리 직전에 똑같이 확인한다.
	* - 브랜드와 계정 짝이 다르면 막는다
	* - 연결이 만료·해제되었으면 막는다
	* - 일반 지식 문장을 확인하지 않았으면 막는다
	* - 홍보·협찬 계정은 캡션 첫 줄에 광고 표시를 넣는다
	*/
public class PublishService {

	private final UnitOfWork work;
	private final PublishableAds contents;
	private final IgAccountStore accounts;
	private final PostStore posts;
	private final JobScheduler jobs;

	public PublishService(PublishableAds contents, IgAccountStore accounts,
			PostStore posts, JobScheduler jobs, UnitOfWork work) {
		this.work = work;
		this.contents = contents;
		this.accounts = accounts;
		this.posts = posts;
		this.jobs = jobs;
	}

	public record Checked(Content content, AdRequest request, IgAccount account) {
	}

	public Checked check(UserId user, UUID contentId, UUID igAccountId) {
		Content content = contents.find(user, contentId).orElseThrow(() -> new NotFoundException("결과물"));
		AdRequest request = contents.request(user, content.requestId()).orElseThrow(() -> new NotFoundException("요청"));
		IgAccount acc = accounts.forBrand(user, request.brandId())
				.orElseThrow(() -> new ConflictException("이 브랜드에 연결된 인스타 계정이 없습니다"));
		if (!acc.id().equals(igAccountId)) {
			throw new ConflictException("브랜드에 연결된 계정과 게시하려는 계정이 다릅니다. 화면을 새로고침해주세요");
		}
		if (!acc.canPublish(OffsetDateTime.now())) {
			throw new ConflictException("@" + acc.username() + " 연결이 만료되었습니다. 브랜드 관리에서 다시 연결해주세요");
		}
		if (!content.knowledgeConfirmed()) {
			throw new ConflictException("'일반 지식' 문장을 먼저 확인해주세요");
		}
		if (!content.hasPublishableCardCount()) {
			throw new ConflictException("캐러셀은 2~10장이어야 합니다");
		}
		return new Checked(content, request, acc);
	}

	public UUID publish(UserId user, UUID contentId, UUID igAccountId) {
		return publish(user, contentId, igAccountId, false);
	}

	/**
	 * 자동 게시: 결과물마다 한 번만 건다. 예전 게시가 실패로 적혔어도 다시 걸지 않는다
	 * (결과를 확인하지 못해 실패로 적혔지만 인스타에는 올라갔을 수 있다. 다시 올릴지는 사용자가 정한다)
	 */
	public UUID autoPublish(UserId user, UUID contentId, UUID igAccountId) {
		return publish(user, contentId, igAccountId, true);
	}

	private UUID publish(UserId user, UUID contentId, UUID igAccountId, boolean once) {
		return work.locked(user, "publish:" + contentId, () -> {
			Checked c = check(user, contentId, igAccountId);
			if (once && !posts.forContent(user, contentId).isEmpty()) throw new ConflictException("이미 게시를 걸었던 광고입니다");
			for (var p : posts.forContent(user, contentId)) {
				if (p.status() == Post.Status.PUBLISHED) throw new ConflictException("이미 게시한 광고입니다");
				if (p.status() == Post.Status.QUEUED) throw new ConflictException("지금 게시하고 있습니다");
			}
			UUID postId = posts.create(user, contentId, c.account().id());
			jobs.enqueue(user, c.request().id(), JobKind.PUBLISH,
					Map.of("postId", postId.toString(), "contentId", contentId.toString(),
							"igAccountId", igAccountId.toString()));
			return postId;
		});
	}

	public Post post(UserId user, UUID id) {
		return posts.find(user, id).orElseThrow();
	}

	public List<Post> posts(UserId user, UUID contentId) {
		return posts.forContent(user, contentId);
	}
}
