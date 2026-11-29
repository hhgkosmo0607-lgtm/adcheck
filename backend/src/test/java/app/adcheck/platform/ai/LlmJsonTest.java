package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class LlmJsonTest {

	JsonMapper mapper = JsonMapper.builder().build();

	record Issues(List<String> issues) {
	}

	@Test
	void readsPlainAndFencedJson() {
		assertThat(LlmJson.parse(mapper, "```json\n{\"issues\": [\"a\"]}\n```", Issues.class).issues()).containsExactly("a");
	}

	/** 실제 AI에서 발견: JSON을 쓰고 "Wait, ..." 혼잣말 뒤에 고친 JSON을 한 번 더 써서 읽기가 실패했다 */
	@Test
	void takesTheLastCompleteObjectWhenTheAnswerHasSeveral() {
		String text = """
				{"issues": ["처음 답"]}
				Wait, 다시 보니 "{" 괄호가 든 문장도 있네요. 고친 답:
				{"issues": ["고친 답 {괄호}"]}
				""";
		assertThat(LlmJson.parse(mapper, text, Issues.class).issues()).containsExactly("고친 답 {괄호}");
		assertThat(LlmJson.objects(text)).hasSize(2);
	}

	@Test
	void failsWhenThereIsNoObject() {
		assertThatThrownBy(() -> LlmJson.parse(mapper, "Wait, 잠시만요", Issues.class)).isInstanceOf(LlmException.class);
	}

	@Test
	void rawNewlinesInsideStringsAreReadLeniently() {
		// 가벼운 모델이 HTML 문자열 안에 줄바꿈을 이스케이프하지 않고 넣은 실제 모양
		var parsed = LlmJson.parse(mapper, "{\"issues\": [\"<div>\n  <h1 data-slot=\\\"title\\\"></h1>\n</div>\"]}", Issues.class);
		assertThat(parsed.issues()).containsExactly("<div>\n  <h1 data-slot=\"title\"></h1>\n</div>");
		assertThatThrownBy(() -> LlmJson.parse(mapper, "{\"issues\": [\"끝나지 않은", Issues.class)).isInstanceOf(LlmException.class);
	}
}
