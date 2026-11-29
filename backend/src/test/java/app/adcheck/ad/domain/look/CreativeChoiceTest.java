package app.adcheck.ad.domain.look;

import app.adcheck.shared.domain.TextLayout;

import static org.assertj.core.api.Assertions.*;

import java.util.Set;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CreativeChoiceTest {
	private CreativeChoice choice(CreativeChoice.Layout layout) {
		return new CreativeChoice("choice-v1", CreativeChoice.Direction.FEATURE,
				Set.of(CreativeChoice.Preference.BIG_PHOTO, CreativeChoice.Preference.SHORT_COPY), layout);
	}
	@Test void oldLookJsonStillWorks() {
		Look old = JsonMapper.builder().build().readValue("{\"color\":\"#123456\",\"textLayout\":\"OVERLAY\"}", Look.class);
		assertThat(old.creativeChoice()).isNull();
		assertThat(old.textLayoutOrDefault()).isEqualTo(TextLayout.OVERLAY);
	}
	@Test void choiceSurvivesJsonAndRememberedOptions() {
		var mapper = JsonMapper.builder().build();
		Look look = new Look(null, true, false, null, null, null, null, choice(CreativeChoice.Layout.PHOTO_FIRST));
		Look stored = mapper.readValue(mapper.writeValueAsString(look), Look.class);
		assertThat(stored).isEqualTo(look);
		assertThat(stored.orOptions(new Look(null, false, true)).creativeChoice()).isEqualTo(look.creativeChoice());
		assertThat(stored.textLayoutOrDefault()).isEqualTo(TextLayout.SEPARATE);
		assertThat(Look.NONE.orOptions(look).creativeChoice()).isNull();
	}
	@Test void invalidVersionAndMissingPreferenceAreRejected() {
		assertThatThrownBy(() -> new CreativeChoice("unknown", CreativeChoice.Direction.PHOTO, Set.of(), CreativeChoice.Layout.PHOTO_FIRST)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new CreativeChoice("choice-v1", CreativeChoice.Direction.PHOTO, Set.of(), CreativeChoice.Layout.PHOTO_FIRST)).isInstanceOf(IllegalArgumentException.class);
	}
	@Test void photoAndLifestyleRequirementsBelongToChoice() {
		assertThat(choice(CreativeChoice.Layout.PHOTO_FIRST).photoProblem(0, 0)).isPresent();
		assertThat(choice(CreativeChoice.Layout.PHOTO_FIRST).photoProblem(1, 0)).isEmpty();
		var life = new CreativeChoice("choice-v1", CreativeChoice.Direction.LIFESTYLE, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.PHOTO_FIRST);
		assertThat(life.photoProblem(1, 0)).isPresent();
		assertThat(life.photoProblem(1, 1)).isEmpty();
	}
	@Test void layoutChangesPhotoAllocation() {
		assertThat(choice(CreativeChoice.Layout.PHOTO_FIRST).photoMin()).isGreaterThan(choice(CreativeChoice.Layout.COPY_FIRST).photoMin());
	}
	@Test void onlyV2ReviewLimitsQuoteLength() {
		for (int length : new int[] {120, 121, 300}) {
			var evidence = new CreativeEvidence(null, new CreativeEvidence.Review(
					app.adcheck.support.Samples.PRODUCT_ID, "가".repeat(length), "https://example.com/review", true), null);
			assertThat(new CreativeChoice("choice-v1", CreativeChoice.Direction.REVIEW, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, evidence).materialProblem()).isEmpty();
			if (length == 120) assertThat(new CreativeChoice("choice-v2", CreativeChoice.Direction.REVIEW, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, evidence).materialProblem()).isEmpty();
			else assertThat(new CreativeChoice("choice-v2", CreativeChoice.Direction.REVIEW, Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, evidence).materialProblem()).hasValue("카드에 그대로 싣는 후기는 120자까지예요. 더 짧은 후기를 골라주세요");
		}
	}

	@Test void onlyV2ComparisonLimitsCardTextBeforeSaving() {
		var items = java.util.List.of(new CreativeEvidence.Item(app.adcheck.support.Samples.PRODUCT_ID, "p1_fact_01"),
				new CreativeEvidence.Item(new java.util.UUID(0, 2), "p2_fact_01"));
		for (int[] lengths : new int[][] {{30, 20}, {31, 20}, {30, 21}, {80, 40}}) {
			var evidence = new CreativeEvidence(new CreativeEvidence.Comparison("가".repeat(lengths[0]), "나".repeat(lengths[1]),
					java.time.LocalDate.of(2026, 10, 19), items, true), null, null);
			for (var version : java.util.List.of("choice-v1", "choice-v2")) {
				var choice = new CreativeChoice(version, CreativeChoice.Direction.COMPARISON,
						Set.of(CreativeChoice.Preference.FLOW), CreativeChoice.Layout.COPY_FIRST, evidence);
				if (version.equals("choice-v1") || lengths[0] == 30 && lengths[1] == 20)
					assertThat(choice.materialProblem()).isEmpty();
				else {
					assertThat(choice.materialProblem()).hasValue("카드에 싣는 비교 기준은 30자, 단위는 20자까지예요");
					assertThatThrownBy(() -> app.adcheck.ad.domain.context.CreativeMaterials.material(choice))
							.isInstanceOf(app.adcheck.shared.domain.error.BadRequestException.class).hasMessageContaining("30자, 단위는 20자");
				}
			}
		}
	}

}
