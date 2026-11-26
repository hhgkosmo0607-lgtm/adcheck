package app.briefly.catalog.adapter.out.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.shared.domain.ai.Stage;

import app.briefly.support.Samples;
import app.briefly.support.ScriptedLlmClient;

/** 장점 찾기: AI 후보를 그대로 믿지 않고 거른다. */
class FactSuggesterTest {

	static final String PAGE = """
			소복 린넨 셔츠
			소재 : 린넨 100%
			사이즈 : FREE (가슴단면 60cm)
			세탁 : 손세탁 권장
			""";

	@Test
	void keepsOnlyWhatThePageOrPhotoActuallyShows() {
		var llm = new ScriptedLlmClient().on(Stage.FACTS, """
				{"facts": [
				  {"content": "린넨 100% 원단", "source": "PAGE", "quote": "소재 : 린넨 100%"},
				  {"content": "가슴단면 60cm 넉넉한 핏", "source": "PAGE", "quote": "가슴단면60cm"},
				  {"content": "구김 방지 가공", "source": "PAGE", "quote": "구김 방지 가공 원단"},
				  {"content": "항균 원단", "source": "PHOTO", "quote": ""},
				  {"content": "아토피 피부에도 순한", "source": "PAGE", "quote": "소재 : 린넨 100%"},
				  {"content": "보온 12시간", "source": "PAGE", "quote": "세탁 : 손세탁 권장"},
				  {"content": "단추 여밈 디자인", "source": "PHOTO", "quote": ""},
				  {"content": "단추 여밈 디자인", "source": "PHOTO", "quote": ""}
				]}
				""");
		var found = new FactSuggester(llm, new FactPrompts(), JsonMapper.builder().build())
				.suggest(Samples.ctx(), PAGE, List.of()).suggestions();

		// 페이지에 없는 인용(구김 방지), 사진으로 단정한 효능(항균), 질병 표현(아토피), 이미 있는 장점(보온 12시간), 중복은 빠진다
		assertThat(found).extracting(FactSuggester.Suggestion::content)
				.containsExactly("린넨 100% 원단", "가슴단면 60cm 넉넉한 핏", "단추 여밈 디자인");
		assertThat(found.getFirst().evidence()).isEqualTo("판매 페이지 표기: “소재 : 린넨 100%”");
		assertThat(found.getLast().source()).isEqualTo(FactSuggester.Source.PHOTO);
		assertThat(found.getLast().evidence()).isEqualTo("제품 사진에서 확인");
		// AI에는 페이지 글과 이미 등록된 장점을 보낸다
		assertThat(llm.calls.getFirst().user()).contains("소재 : 린넨 100%", "- 보온 12시간");
	}

	@Test
	void withoutAPagePageClaimsAreDropped() {
		var llm = new ScriptedLlmClient().on(Stage.FACTS, """
				{"facts": [{"content": "린넨 100% 원단", "source": "PAGE", "quote": "린넨 100%"},
				           {"content": "베이지 컬러", "source": "PHOTO"}]}
				""");
		var found = new FactSuggester(llm, new FactPrompts(), JsonMapper.builder().build())
				.suggest(Samples.ctx(), null, List.of()).suggestions();
		assertThat(found).extracting(FactSuggester.Suggestion::content).containsExactly("베이지 컬러");
	}

	@Test
	void pageOnlyClaimsKeepAWarningButOrdinaryFactsDoNot() {
		var llm = new ScriptedLlmClient().on(Stage.FACTS, """
				{"facts": [{"content": "업계 최고 흡수력", "source": "PAGE", "quote": "업계 최고 흡수력"},
				           {"content": "가슴단면 60cm 넉넉한 핏", "source": "PAGE", "quote": "가슴단면 60cm"},
				           {"content": "베이지 컬러", "source": "PHOTO"}]}
				""");
		var found = new FactSuggester(llm, new FactPrompts(), JsonMapper.builder().build())
				.suggest(Samples.ctx(), PAGE + "업계 최고 흡수력\n", List.of()).suggestions();
		// 판매 페이지 인용만 있는 최상급은 후보로 남기되 경고를 단다 (광고 검사는 그대로)
		assertThat(found).extracting(FactSuggester.Suggestion::content)
				.containsExactly("업계 최고 흡수력", "가슴단면 60cm 넉넉한 핏", "베이지 컬러");
		assertThat(found.getFirst().warning()).isEqualTo(FactSuggester.Suggestion.PAGE_CLAIM_WARNING);
		assertThat(found.get(1).warning()).isNull();
		assertThat(found.getLast().warning()).isNull();
	}
}
