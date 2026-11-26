package app.briefly.page.domain;

/** 검수 결과의 무게. FAIL은 내보내기를 막고, CHECK는 사람이 한 번 보라는 표시다. */
public enum Severity {
	FAIL, CHECK;

	public boolean blocks() {
		return this == FAIL;
	}
}
