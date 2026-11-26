package app.briefly.ad.domain.look;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 웹의 규칙 표와 자바 도메인의 방향·자료·사진 비율이 같은지 검사한다. */
class CreativeRulesContractTest {
	record Rules(Map<String, DirectionRule> directions, PhotoMin photoMin, int reviewQuoteMax, int comparisonCriterionMax, int comparisonUnitMax) {}
	record DirectionRule(CreativeChoice.Layout layout, boolean sceneRequired, String evidence, boolean allowsTopic) {}
	record PhotoMin(double photoFirst, double bigPhoto, double copyFirst) {}

	@Test
	void webRulesMatchDomain() throws Exception {
		Path path = Path.of(System.getProperty("briefly.repoRoot", ".."),
				"web/src/domain/ad-create/creative-rules.json");
		Rules rules = JsonMapper.builder().build().readValue(Files.readString(path), Rules.class);
		assertThat(rules.directions().keySet()).containsExactlyInAnyOrderElementsOf(
				Arrays.stream(CreativeChoice.Direction.values()).map(Enum::name).toList());
		assertThat(rules.reviewQuoteMax()).isEqualTo(CreativeChoice.REVIEW_QUOTE_MAX);
		assertThat(rules.comparisonCriterionMax()).isEqualTo(CreativeChoice.COMPARISON_CRITERION_MAX);
		assertThat(rules.comparisonUnitMax()).isEqualTo(CreativeChoice.COMPARISON_UNIT_MAX);
		var materials = materials();
		for (var direction : CreativeChoice.Direction.values()) {
			var rule = rules.directions().get(direction.name());
			assertThat(rule.layout()).as("%s 기본 배치", direction).isNotNull();
			assertThat(rule.sceneRequired()).as("%s 사용 장면", direction).isEqualTo(direction.requiresScene());
			assertThat(rule.allowsTopic()).as("%s 주제 글", direction).isEqualTo(direction.allowsTopic());
			assertThat(rule.evidence() == null || materials.containsKey(rule.evidence())).as("%s 자료 이름", direction).isTrue();
			assertThat(direction.materialProblem(null).isEmpty()).as("%s 자료 없음", direction).isEqualTo(rule.evidence() == null);
			materials.forEach((name, material) ->
					assertThat(direction.materialProblem(material).isEmpty()).as("%s 자료 %s", direction, name).isEqualTo(name.equals(rule.evidence())));
			for (var layout : CreativeChoice.Layout.values()) {
				for (var preference : CreativeChoice.Preference.values()) {
					var choice = new CreativeChoice(CreativeChoice.VERSION, direction, Set.of(preference), layout);
					double expected = layout == CreativeChoice.Layout.COPY_FIRST ? rules.photoMin().copyFirst()
							: preference == CreativeChoice.Preference.BIG_PHOTO ? rules.photoMin().bigPhoto() : rules.photoMin().photoFirst();
					assertThat(choice.photoMin()).as("%s %s %s 사진 비율", direction, layout, preference).isEqualTo(expected);
				}
			}
		}
	}

	private static Map<String, CreativeEvidence> materials() {
		UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
		UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
		LocalDate date = LocalDate.of(2026, 10, 19);
		var out = new LinkedHashMap<String, CreativeEvidence>();
		out.put("comparison", new CreativeEvidence(new CreativeEvidence.Comparison("무게", "g", date,
				List.of(new CreativeEvidence.Item(first, "p1_weight"), new CreativeEvidence.Item(second, "p2_weight")), true), null, null));
		out.put("review", new CreativeEvidence(null, new CreativeEvidence.Review(first, "가벼워요", "https://example.com/review", true), null));
		out.put("offer", new CreativeEvidence(null, null, new CreativeEvidence.Offer(first, 2000L, 1000L, date, date,
				"조건 없음", "https://example.com/offer", "https://example.com/buy", true)));
		return out;
	}
}
