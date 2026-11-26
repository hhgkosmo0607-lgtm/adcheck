package app.briefly.ad.domain;

import java.util.List;

/** 표지 다른 안. 훅 유형과 문장, 근거 사실 번호를 함께 보관한다. */
public record CoverOption(String hook, String title, String subtitle, List<String> factIds) {

	public CoverOption {
		factIds = factIds == null ? List.of() : List.copyOf(factIds);
	}
}
