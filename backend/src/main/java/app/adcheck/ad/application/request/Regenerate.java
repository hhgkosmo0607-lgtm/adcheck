package app.adcheck.ad.application.request;

import java.util.UUID;

import app.adcheck.ad.application.port.AdRequestStore;
import app.adcheck.ad.domain.AdRequest;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;

/** 같은 브리프로 새 버전을 요청한다. */
public class Regenerate {
	private final AdRequestStore requests;
	private final SubmitAd submission;

	public Regenerate(AdRequestStore requests, SubmitAd submission) {
		this.requests = requests;
		this.submission = submission;
	}

	public void regenerate(UserId user, UUID requestId) {
		AdRequest req = requests.find(user, requestId).orElseThrow(() -> new NotFoundException("요청"));
		if (req.phase() != AdRequest.Phase.SUBMITTED) throw new ConflictException("아직 브리프가 완성되지 않았습니다");
		submission.enqueue(user, requestId);
	}
}
