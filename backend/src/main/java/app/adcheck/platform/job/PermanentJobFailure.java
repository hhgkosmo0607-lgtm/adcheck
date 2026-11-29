package app.adcheck.platform.job;

/** 다시 해도 같은 결과인 실패. 재시도하지 않고 사용자에게 알린다. */
public class PermanentJobFailure extends RuntimeException {

	private final String payload;

	public PermanentJobFailure(String message, String payload) {
		super(message);
		this.payload = payload;
	}

	public String payload() {
		return payload;
	}
}
