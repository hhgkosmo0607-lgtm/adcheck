package app.briefly.platform.ai;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import app.briefly.shared.domain.ai.Stage;

/**
 * AI 호출 한 번. json=true면 JSON 객체만 돌려받는다.
 * images가 있으면 글과 함께 보낸다 (사진 고르기처럼 이미지를 봐야 하는 단계).
 * schema(없을 수 있음)가 있으면 구조화 출력을 지원하는 제공자는 그 모양대로만 답한다.
 */
public record LlmCall(Stage stage, String system, String user, boolean json, double temperature, List<LlmImage> images,
		// 스키마가 없는 호출을 JSON으로 적을 때는 예전과 같은 모양이 되게 칸을 빼 둔다 (지시문 고정 파일 비교)
		@JsonInclude(JsonInclude.Include.NON_NULL) LlmSchema schema) {

	public LlmCall {
		images = images == null ? List.of() : List.copyOf(images);
	}

	public LlmCall(Stage stage, String system, String user, boolean json, double temperature, List<LlmImage> images) {
		this(stage, system, user, json, temperature, images, null);
	}

	public LlmCall(Stage stage, String system, String user, boolean json, double temperature) {
		this(stage, system, user, json, temperature, List.of());
	}

	public static LlmCall json(Stage stage, String system, String user) {
		return new LlmCall(stage, system, user, true, 0.4);
	}

	/** 같은 호출에 답의 모양(JSON 스키마)을 붙인다 */
	public LlmCall withSchema(LlmSchema shape) {
		return new LlmCall(stage, system, user, json, temperature, images, shape);
	}
}
