package app.adcheck.ad.domain;

/** 내용에 맞춰 줄인 장수. 참고 사항과 결과 안내를 같은 값으로 만든다. */
public record CardAdjustment(int requested, int facts, int actual) {
	public String message() {
		return "장점이 %d개라 카드를 %d장으로 만들었어요".formatted(facts, actual);
	}

	public CopyNotice notice() {
		return new CopyNotice(CopyNotice.Kind.FIXED, 0, null, null, message());
	}
}
