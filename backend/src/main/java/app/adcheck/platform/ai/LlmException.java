package app.adcheck.platform.ai;

import java.math.BigDecimal;

import app.adcheck.shared.domain.RetryableFailure;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;

/** AI 호출 실패. kind로 처리 방법을 나눈다 (사용자 키의 인증·잔액 문제는 서비스 기본 AI로 전환). */
public class LlmException extends RuntimeException implements RetryableFailure {

	public enum Kind {
		AUTH, INSUFFICIENT_CREDIT, RATE_LIMIT, UNAVAILABLE, BAD_RESPONSE,
		/** 모델이 답을 거절했다 (Claude의 stop_reason=refusal). 같은 모델에 다시 물어도 같으므로 재시도하지 않고 예비 제공자로 넘긴다 */
		REFUSED
	}

	private final Kind kind;
	private final BigDecimal billed;

	public LlmException(Kind kind, String message) {
		this(kind, message, null);
	}

	/**
	 * @param billed 답은 못 썼지만 요금은 나간 호출의 비용 (거절·길이 초과·빈 답). 라우터가 지출 한도에 따로 센다 (사용량 기록에 남기려면 usage)
	 */
	public LlmException(Kind kind, String message, BigDecimal billed) {
		super(message);
		this.kind = kind;
		this.billed = billed;
	}

	/** 요금이 나간 실패면 그 비용, 아니면 null */
	public BigDecimal billed() {
		return billed;
	}

	/** 실패한 호출을 사용량 기록에 남길 때 쓰는 모델 이름 */
	public static final String FAILED_MODEL = "failed";

	/**
	 * 실패한 호출의 사용량 줄: 토큰 0, 비용은 청구 금액(없으면 null).
	 * 어느 제공자에서 실패했는지 모르므로 provider는 null이다. 그래서 지출 한도 합(provider별)에는 들지 않고,
	 * 그 비용은 라우터가 따로 센다 (두 번 세지 않는다).
	 */
	public LlmUsage usage(Stage stage, long durationMs) {
		return new LlmUsage(stage, FAILED_MODEL, 0, 0, billed, durationMs);
	}

	@Override
	public boolean temporary() {
		return kind == Kind.UNAVAILABLE || kind == Kind.RATE_LIMIT || kind == Kind.BAD_RESPONSE;
	}

	@Override
	public String failureMessage() {
		return switch (kind) {
			case AUTH -> "AI 연결 인증에 실패했습니다. 관리자에게 문의해주세요";
			case INSUFFICIENT_CREDIT -> "AI 잔액이 부족합니다";
			default -> "AI 서비스가 응답하지 않습니다. 잠시 뒤 다시 만들어주세요";
		};
	}

    public boolean userKeyRejected() { return kind == Kind.AUTH || kind == Kind.INSUFFICIENT_CREDIT; }

	public Kind kind() {
		return kind;
	}
}
