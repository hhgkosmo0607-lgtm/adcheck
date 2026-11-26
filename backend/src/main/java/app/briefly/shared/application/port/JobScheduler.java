package app.briefly.shared.application.port;

import java.util.Map;
import java.util.UUID;

import app.briefly.shared.domain.JobKind;
import app.briefly.shared.domain.UserId;

/** 업무 코드는 작업 대기열의 저장 형식을 모른다. */
public interface JobScheduler {
	UUID enqueue(UserId user, UUID requestId, JobKind kind, Map<String, String> payload);
}
