package app.adcheck.platform.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import app.adcheck.shared.domain.RetryableFailure;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.shared.domain.ai.UsageCarrying;

/**
 * AI 호출 실패. kind로 처리 방법을 나눈다 (사용자 키의 인증·잔액 문제는 서비스 기본 AI로 전환).
 * 실패한 시도의 사용량 줄(usages)을 지닌다: 라우터·한 제공자 경로(ChatLlmClient)가 시도마다 채우고, 라우터를 거치지 않은 실패는
 * {@link LlmClient#completeRecorded}가 한 줄로 채운다. 받은 쪽은 실패를 기록할 때 이 줄들을 남긴다.
 */
public class LlmException extends RuntimeException implements RetryableFailure, UsageCarrying {

	public enum Kind {
		AUTH, INSUFFICIENT_CREDIT, RATE_LIMIT, UNAVAILABLE, BAD_RESPONSE,
		/** 모델이 답을 거절했다 (Claude의 stop_reason=refusal). 같은 모델에 다시 물어도 같으므로 재시도하지 않고 예비 제공자로 넘긴다 */
		REFUSED
	}

	private final Kind kind;
	private final BigDecimal billed;
	/** 답은 못 썼지만 받은 호출의 사용량 (토큰·비용). 실패 줄에 토큰도 남긴다. 모르면 null */
	private final LlmUsage spent;
	/** 실패한 시도들의 사용량 줄. null이면 아직 모름 (completeRecorded가 한 줄로 채운다) */
	private volatile List<LlmUsage> usages;

	public LlmException(Kind kind, String message) {
		this(kind, message, null);
	}

	/**
	 * @param billed 답은 못 썼지만 요금은 나간 호출의 비용 (거절·길이 초과·빈 답). 사용량 줄(usage)의 비용이 되어 기록되면 지출 한도 합에 든다
	 */
	public LlmException(Kind kind, String message, BigDecimal billed) {
		this(kind, message, billed, null);
	}

	private LlmException(Kind kind, String message, BigDecimal billed, LlmUsage spent) {
		super(message);
		this.kind = kind;
		this.billed = billed;
		this.spent = spent;
	}

	/**
	 * 답을 받았지만 쓸 수 없는 실패 (거절·길이 초과·빈 답). 그 답의 토큰과 비용(청구 금액)이 실패 줄에 남는다.
	 *
	 * @param spent 받은 답의 사용량. 비용이 청구 금액이 된다
	 */
	public static LlmException spent(Kind kind, String message, LlmUsage spent) {
		return new LlmException(kind, message, spent == null ? null : spent.costUsd(), spent);
	}

	/** 요금이 나간 실패면 그 비용, 아니면 null */
	public BigDecimal billed() {
		return billed;
	}

	/** 실패한 호출을 사용량 기록에 남길 때 쓰는 모델 이름 */
	public static final String FAILED_MODEL = "failed";

	/**
	 * 실패한 호출의 사용량 줄: 토큰은 받은 답의 것(spent, 없으면 0), 비용은 청구 금액(없으면 null). 모델·제공자를 모를 때 (라우터·한 제공자 경로를 거치지 않은 실패).
	 * provider가 없으므로 지출 한도 합(ProviderSpend, provider별)에는 들지 않는다.
	 */
	public LlmUsage usage(Stage stage, long durationMs) {
		return usage(stage, null, null, durationMs);
	}

	/**
	 * @param model 실패한 모델. 모델 칸에 "failed:모델"로 남는다. 모르면 null
	 * @param provider 부른 제공자 이름(ANTHROPIC 등). 성공한 줄과 같이 지출 한도 합(ProviderSpend)에 청구 금액이 든다
	 */
	public LlmUsage usage(Stage stage, String model, String provider, long durationMs) {
		String name = model == null ? FAILED_MODEL : FAILED_MODEL + ":" + model;
		if (spent != null) {
			return new LlmUsage(stage, name, spent.promptTokens(), spent.completionTokens(), spent.reasoningTokens(), billed, durationMs,
					provider, spent.cacheReadTokens());
		}
		return new LlmUsage(stage, name, 0, 0, 0, billed, durationMs, provider, null);
	}

	/** 실패한 시도들의 사용량 줄 (시도 순서). 시도하지 않았거나 아직 모르면 빈 목록 */
	@Override
	public List<LlmUsage> usages() {
		var u = usages;
		return u == null ? List.of() : u;
	}

	/** 라우터·한 제공자 경로가 이 호출에서 실패한 시도들을 적는다 (부를 곳이 없어 시도하지 않았으면 빈 목록) */
	public LlmException withUsages(List<LlmUsage> attempts) {
		this.usages = List.copyOf(attempts);
		return this;
	}

	/** 이 호출 앞에 실패한 시도들(사용자 키 경로 등)을 앞에 붙인다. 이 예외의 줄이 아직 없으면 earlier만 남는다 */
	LlmException after(List<LlmUsage> earlier) {
		if (earlier.isEmpty()) return this;
		var all = new ArrayList<LlmUsage>(earlier);
		all.addAll(usages());
		return withUsages(all);
	}

	/** 사용량 줄이 아직 없으면 이 호출 한 번의 줄로 채운다 */
	LlmException recorded(Stage stage, long durationMs) {
		if (usages == null) usages = List.of(usage(stage, durationMs));
		return this;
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
