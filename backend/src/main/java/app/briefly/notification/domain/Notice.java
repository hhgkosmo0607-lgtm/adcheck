package app.briefly.notification.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 앱에 보여 줄 알림 문구와 열 화면을 정하는 값. */
public record Notice(Type type, UUID requestId, boolean autoPublished) {

	public enum Type {
		AD_DONE, AD_FAILED, POST_DONE, POST_FAILED
	}

	public String title() {
		return switch (type) {
			case AD_DONE -> "광고가 완성됐어요";
			case AD_FAILED -> "광고를 만들지 못했어요";
			case POST_DONE -> "인스타에 올렸어요";
			case POST_FAILED -> "인스타에 올리지 못했어요";
		};
	}

	public String body() {
		return switch (type) {
			case AD_DONE -> autoPublished ? "자동 게시를 켜 둬서 인스타에 올리는 중이에요" : "결과를 확인하고 인스타에 올려 보세요";
			case AD_FAILED -> "이유를 확인하고 다시 만들어 주세요";
			case POST_DONE -> "게시물을 확인해 보세요";
			case POST_FAILED -> "이유를 확인하고 다시 게시해 주세요";
		};
	}

	public Map<String, String> data() {
		Map<String, String> data = new LinkedHashMap<>();
		data.put("type", type.name());
		if (requestId != null) data.put("requestId", requestId.toString());
		return data;
	}
}
