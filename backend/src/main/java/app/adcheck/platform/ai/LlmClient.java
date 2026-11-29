package app.adcheck.platform.ai;

public interface LlmClient {

	LlmResult complete(LlmCall call);

	/**
	 * complete와 같고, 실패하면 예외에 사용량 줄을 채워 던진다 (라우터가 시도마다 채웠으면 그대로,
	 * 아니면 이 호출 한 번: 토큰 0·청구 금액·걸린 시간). 호출하는 쪽은 성공이면 {@link LlmResult#usages()},
	 * 실패면 {@link LlmException#usages()}를 기록한다.
	 */
	default LlmResult completeRecorded(LlmCall call) {
		long started = System.nanoTime();
		try {
			return complete(call);
		} catch (LlmException e) {
			throw e.recorded(call.stage(), (System.nanoTime() - started) / 1_000_000);
		}
	}
}
