package app.briefly.shared.domain.error;

/** 지금 상태에서는 할 수 없는 요청 (예: 연결이 만료된 계정에 게시). */
public class ConflictException extends RuntimeException {

	public ConflictException(String message) {
		super(message);
	}
}
