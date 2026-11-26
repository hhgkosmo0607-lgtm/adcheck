package app.briefly.publishing.application.port;

public class InstagramException extends RuntimeException {

	public enum Kind {
		AUTH, PERMISSION, RATE_LIMIT, MEDIA,
		/** Meta가 앱의 API 사용을 막음 ("API access blocked"). 사용자가 다시 해도 안 되고 운영자가 Meta 앱 설정을 확인해야 한다. */
		APP_BLOCKED,
		/** 응답을 못 받음 (시간 초과·연결 끊김). 인스타 쪽에서 처리됐는지 알 수 없다. */
		NETWORK,
		/**
		 * 인스타가 스팸 방지로 이 계정의 활동을 잠시 제한함 (code 4 / subcode 2207051, "커뮤니티를 보호하기 위해 특정 활동을 제한").
		 * 한도가 아니라서 시간이 지나도 저절로 풀린다는 보장이 없고, 게시물이 이미 올라갔는데 이 오류가 오기도 한다 (2026-10-15 실제로 겪음).
		 */
		RESTRICTED,
		OTHER
	}

	private final Kind kind;

	public InstagramException(Kind kind, String message) {
		super(message);
		this.kind = kind;
	}

	public Kind kind() {
		return kind;
	}
}
