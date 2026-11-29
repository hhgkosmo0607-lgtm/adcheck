package app.adcheck.ad.application.content;

import java.util.UUID;

import app.adcheck.ad.application.port.ContentStore;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.NotFoundException;

/** 일반 지식 문장을 확인했다고 기록한다. */
public class ConfirmKnowledge {
	private final ContentStore contents;

	public ConfirmKnowledge(ContentStore contents) {
		this.contents = contents;
	}

	public void confirm(UserId user, UUID id) {
		if (!contents.confirmKnowledge(user, id)) throw new NotFoundException("결과물");
	}
}
