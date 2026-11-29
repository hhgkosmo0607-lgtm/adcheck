package app.adcheck.ad.adapter.in.web;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import app.adcheck.ad.adapter.ProblemJson;
import app.adcheck.ad.domain.BriefDraft;
import app.adcheck.ad.domain.CardAdjustment;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.domain.JobStage;

class RequestStageTest {
	@Test
	void responseSchemasKeepExistingNamesAndFields() throws Exception {
		var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
		var source = Path.of(System.getProperty("adcheck.repoRoot", ".."), "web/src/api/openapi.json");
		var schemas = mapper.readTree(Files.readString(source)).path("components").path("schemas");
		for (Class<?> type : List.of(RequestViews.RequestView.class, RequestViews.ContentView.class, RequestViews.BriefView.class, RequestViews.ReviewView.class,
				ProblemJson.class)) {
			var resolved = ModelConverters.getInstance()
					.resolveAsResolvedSchema(new AnnotatedType(type));
			var schema = type.getAnnotation(Schema.class);
			String name = schema == null ? type.getSimpleName() : schema.name();
			var actual = io.swagger.v3.core.util.Json.mapper().valueToTree(resolved.schema);
			assertThat(mapper.readTree(actual.toString()).path("properties")).isEqualTo(schemas.path(name).path("properties"));
		}
	}

	@Test
	void briefResponseKeepsCompleteAndHidesStoredAdjustment() {
		var builder = BriefDraft.empty().toBuilder();
		builder.adjustment = new CardAdjustment(9, 3, 6);
		var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
		var json = mapper.valueToTree(RequestViews.BriefView.of(builder.build()));
		assertThat(json.has("adjustment")).isFalse();
		assertThat(json.path("complete").asBoolean()).isFalse();
	}

	@Test
	void photoCountIsIgnoredBeforePayloadValidation() {
		for (int count : new int[] { 1, 2, 10, 99 }) {
			var input = new RequestController.CreateRequest(null, null, null, app.adcheck.ad.domain.TemplateType.PHOTO_ONLY,
					null, null, null, null, null, count, null, null, null);
			assertThat(input.cardCount()).isNull();
		}
		var input = new RequestController.CreateRequest(null, null, null, app.adcheck.ad.domain.TemplateType.PRODUCT_INTRO,
				null, null, null, null, null, 2, null, null, null);
		assertThat(input.cardCount()).isEqualTo(2);
	}

	@Test
	void knownStagesKeepTheirApiValues() {
		for (JobStage stage : JobStage.values()) {
			assertThat(RequestController.stage(stage.name())).isEqualTo(stage);
		}
	}

	@Test
	void missingStageIsNull() {
		assertThat(RequestController.stage(null)).isNull();
	}

	@Test
	void unknownStageIsNull() {
		assertThat(RequestController.stage("OTHER_MODULE_STAGE")).isNull();
		assertThat(RequestController.stage("")).isNull();
	}
}
