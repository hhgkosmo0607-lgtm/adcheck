package app.briefly.publishing.application;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import app.briefly.ad.application.api.PublishableAds;
import app.briefly.ad.domain.AdRequest;
import app.briefly.ad.domain.Content;
import app.briefly.publishing.application.port.IgAccountStore;
import app.briefly.publishing.application.port.PostStore;
import app.briefly.publishing.domain.IgAccount;
import app.briefly.publishing.domain.Post;
import app.briefly.shared.application.port.JobScheduler;
import app.briefly.shared.application.port.UnitOfWork;
import app.briefly.shared.domain.JobKind;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.ConflictException;
import app.briefly.shared.domain.error.NotFoundException;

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
		return work.locked(user, "publish:" + contentId, () -> {
			Checked c = check(user, contentId, igAccountId);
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
