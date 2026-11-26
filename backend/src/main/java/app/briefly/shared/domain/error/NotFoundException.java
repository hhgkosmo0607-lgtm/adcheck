package app.briefly.shared.domain.error;

/** 없거나, 다른 사용자의 것. 둘을 구분하지 않는다 (남의 데이터가 있다는 사실도 숨김). */
public class NotFoundException extends RuntimeException {

	public NotFoundException(String what) {
		super(what + "을(를) 찾을 수 없습니다");
	}
}
