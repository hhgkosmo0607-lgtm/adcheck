package app.briefly.shared.domain;

/** 작업 상태값 (규격 3). 작업 처리가 바꾸고 화면이 보여준다. */
public enum JobStatus {
	QUEUED("대기"),
	RUNNING("제작 중"),
	DONE("완료"),
	FAILED("실패");

	private final String label;

	JobStatus(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
