package app.briefly.shared.domain;

import java.util.UUID;

/** 로그인한 사용자. 컨트롤러 파라미터로 받으면 로그인 토큰에서 꺼내 준다. */
public record UserId(UUID value) {

	public UserId {
		if (value == null) throw new IllegalArgumentException("user id");
	}

	@Override
	public String toString() {
		return value.toString();
	}
}
