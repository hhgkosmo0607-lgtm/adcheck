package app.adcheck.platform.job;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.adcheck.shared.domain.JobKind;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.UserId;

/** @param token 가져간 표 (jobs.claim_token). 가져갈 때마다 새로 받는다. 완료·실패 등은 이 표로 적는다 */
public record Job(UUID id, UserId user, UUID requestId, JobKind kind, JobStatus status, int attempts, int maxAttempts,
		String payload, String stage, String error, UUID token) {

	/** 가져가지 않은 작업 (표 없음) */
	public Job(UUID id, UserId user, UUID requestId, JobKind kind, JobStatus status, int attempts, int maxAttempts,
			String payload, String stage, String error) {
		this(id, user, requestId, kind, status, attempts, maxAttempts, payload, stage, error, null);
	}

	private static final Pattern DEFERRALS = Pattern.compile("\"deferrals\"\\s*:\\s*(\\d+)");

	/** 지금까지 미룬 횟수 (payload.deferrals, JobQueue.defer가 센다) */
	public int deferrals() {
		if (payload == null) return 0;
		Matcher m = DEFERRALS.matcher(payload);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}
}
