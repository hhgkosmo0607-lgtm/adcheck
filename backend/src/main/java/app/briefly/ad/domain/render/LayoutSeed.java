package app.briefly.ad.domain.render;

import java.util.UUID;

public final class LayoutSeed {
	private LayoutSeed() {}

	/** 같은 요청은 항상 같은 레이아웃 시드 (다시 만들기·고치기·되돌리기에서도 모양이 안 바뀐다) */
	public static long of(UUID requestId) {
		return requestId.getMostSignificantBits() ^ requestId.getLeastSignificantBits();
	}
}
