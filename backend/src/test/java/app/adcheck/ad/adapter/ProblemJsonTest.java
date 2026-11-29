package app.adcheck.ad.adapter;

import tools.jackson.databind.JsonNode;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.check.CopyRule;
import app.adcheck.ad.domain.check.Fallback;
import app.adcheck.ad.domain.check.Problem;
import tools.jackson.databind.json.JsonMapper;

/** 저장된 검수 JSON과 화면의 규칙 이름은 enum으로 바꾼 뒤에도 그대로다. */
class ProblemJsonTest {
	private final JsonMapper mapper = JsonMapper.builder().build();

	@Test
	void everyAutomaticRuleKeepsItsJsonAndFeedbackName() {
		for (CopyRule rule : CopyRule.values()) {
			if (rule == CopyRule.COMPLIANCE || rule == CopyRule.LEGACY) continue;
			var problem = Problem.format(2, "body", rule, "설명", "필수 글");
			var json = mapper.valueToTree(ProblemJson.of(problem));
			assertThat(json.properties().stream().map(Map.Entry::getKey).toList()).containsExactlyInAnyOrder("kind", "card", "slot", "text", "rule", "reason", "suggestion");
			assertThat(json.path("rule").asString()).isEqualTo(rule.label());
			assertThat(mapper.treeToValue(json, ProblemJson.class).toDomain()).isEqualTo(problem);
			assertThat(problem.feedback()).startsWith("[" + rule.label() + "] 2번 카드 body 칸: 설명");
		}
	}

	@Test
	void arbitraryComplianceNameSurvivesOldJsonAndKeepsItsPolicy() {
		String old = """
				{"kind":"COMPLIANCE","card":0,"slot":"caption","text":"원문","rule":"새로운 법규 이름","reason":"확인","suggestion":null}
				""";
		var stored = mapper.readValue(old, ProblemJson.class);
		var problem = stored.toDomain();
		assertThat(problem.rule()).isEqualTo(CopyRule.COMPLIANCE);
		assertThat(Fallback.of(problem)).isEqualTo(Fallback.REMOVE_EXPRESSION);
		assertThat(mapper.<JsonNode>valueToTree(ProblemJson.of(problem))).isEqualTo(mapper.readTree(old));
	}

	@Test
	void unknownStoredFormatNameKeepsOldDefaultFallback() {
		var stored = new ProblemJson(Problem.Kind.FORMAT, 2, "body", null, "옛 규칙 이름", "설명", null);
		assertThat(ProblemJson.of(stored.toDomain())).isEqualTo(stored);
		assertThat(Fallback.of(stored.toDomain())).isEqualTo(Fallback.FACT_TEXT);
	}

	@Test
	void requiredTextPoliciesKeepCardCaptionAndSuggestionConditions() {
		for (var rule : List.of(CopyRule.REQUIRED_MATERIAL, CopyRule.MISSING_COMPARISON)) {
			assertThat(Fallback.of(Problem.format(2, "body", rule, "설명"))).isEqualTo(Fallback.GIVE_UP_LAYOUT);
			assertThat(Fallback.of(Problem.format(0, null, rule, "설명", "필수"))).isEqualTo(Fallback.GIVE_UP_LAYOUT);
		}
		assertThat(Fallback.of(Problem.format(2, "body", CopyRule.REQUIRED_MATERIAL, "설명", "후기"))).isEqualTo(Fallback.ADD_REQUIRED);
		assertThat(Fallback.of(Problem.format(0, "caption", CopyRule.REQUIRED_MATERIAL, "설명", "혜택"))).isEqualTo(Fallback.ADD_REQUIRED);
		assertThat(Fallback.of(Problem.format(2, "body", CopyRule.MISSING_COMPARISON, "설명", "fact_01"))).isEqualTo(Fallback.FACT_TEXT);
		assertThat(Fallback.of(Problem.format(0, "caption", CopyRule.MISSING_COMPARISON, "설명", "fact_01"))).isEqualTo(Fallback.GIVE_UP_LAYOUT);
	}
}
