package app.briefly.ad.application.content;

import java.util.List;
import java.util.UUID;

import app.briefly.ad.application.port.ContentStore;
import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.write.ReviewRound;
import app.briefly.shared.application.port.IdGenerator;
import app.briefly.shared.application.port.UnitOfWork;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.BadRequestException;

/** 이전 버전을 복사해 새 최신 버전으로 만든다. */
public class RestoreVersion {
	private final UnitOfWork work;
	private final ContentVersions versions;
	private final ContentStore contents;
	private final IdGenerator ids;

	public RestoreVersion(ContentVersions versions, ContentStore contents, IdGenerator ids, UnitOfWork work) {
		this.work = work;
		this.versions = versions;
		this.contents = contents;
		this.ids = ids;
	}

	public Saved restore(UserId user, UUID contentId) {
		Content from = versions.find(user, contentId);
		Content latest = contents.latest(user, from.requestId()).orElseThrow();
		if (latest.id().equals(from.id())) throw new BadRequestException("이미 최신 버전입니다");
		UUID id = ids.next();
		return work.locked(user, "content:" + from.requestId(), () -> {
			int version = contents.nextVersion(user, from.requestId());
			contents.insert(user, id, from.requestId(), version, from.plan(), from.copy(), from.cardPaths(), List.of(), 0,
					from.photoPlan(), from.knowledgeConfirmed(), Content.Origin.RESTORE, "v" + from.version() + "(으)로 되돌림",
					from.design(), from.notices());
			for (ReviewRound r : contents.reviews(user, from.id())) contents.insertReview(user, id, r);
			return new Saved(id, version);
		});
	}
}
