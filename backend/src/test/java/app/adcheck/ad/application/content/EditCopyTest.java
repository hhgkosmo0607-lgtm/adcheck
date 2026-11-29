package app.adcheck.ad.application.content;

import app.adcheck.ad.domain.check.CopyRule;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.ad.application.write.CopyEngine;
import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.Content;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.Problem;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.photo.PhotoPlan;
import app.adcheck.ad.domain.write.ReviewRound;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.support.Samples;

/** 거절·확인은 저장하지 않고, 확인을 받은 경고는 검수 기록과 함께 저장한다. */
class EditCopyTest {
	final UserId user = new UserId(UUID.randomUUID());
	final UUID id = UUID.randomUUID();
	final Problem problem = Problem.format(1, "title", CopyRule.AI_STYLE, "문장 확인");
	final FakeVersions versions = new FakeVersions();

	@Test
	void hardProblemsRejectEvenWhenWarningsWereAccepted() {
		var result = edit(List.of(problem), List.of()).edit(user, id, input(true));
		assertThat(result).isInstanceOfSatisfying(EditResult.Rejected.class, r -> {
			assertThat(r.problems()).containsExactly(problem);
			assertThat(r.warnings()).isEmpty();
		});
		assertThat(versions.saves).isZero();
	}

	@Test
	void warningsNeedConfirmationBeforeSaving() {
		var result = edit(List.of(), List.of(problem)).edit(user, id, input(false));
		assertThat(result).isInstanceOfSatisfying(EditResult.NeedsConfirmation.class, r -> {
			assertThat(r.problems()).isEmpty();
			assertThat(r.warnings()).containsExactly(problem);
		});
		assertThat(versions.saves).isZero();
	}

	@Test
	void acceptedWarningsAreSavedAsUnpassedReview() {
		assertThat(edit(List.of(), List.of(problem)).edit(user, id, input(true))).isEqualTo(versions.saved);
		assertThat(versions.saves).isEqualTo(1);
		assertThat(versions.reviews).containsExactly(new ReviewRound(1, false, List.of(problem)));
		assertThat(versions.copy.caption()).isEqualTo("고친 캡션");
		assertThat(versions.copy.cards()).isEqualTo(Samples.productIntro().cards());
		assertThat(versions.origin).isEqualTo(Content.Origin.EDIT);
		assertThat(versions.note).isEqualTo("직접 고침 · 캡션");
	}

	private EditCopy edit(List<Problem> hard, List<Problem> warnings) {
		return new EditCopy(versions, new CopyEngine(null, 0) {
			@Override
			public EditCheck checkEdit(Brief brief, AdContext ctx, CopyResult copy, CopyResult before) {
				return new EditCheck(hard, warnings, List.of());
			}
		});
	}

	private EditCopy.Edit input(boolean accept) {
		return new EditCopy.Edit(List.of(), "고친 캡션", null, accept);
	}

	/** 이미지 저장 대신 호출 횟수와 검수 기록을 확인한다. */
	static class FakeVersions extends ContentVersions {
		final Saved saved = new Saved(UUID.randomUUID(), 2);
		int saves;
		List<ReviewRound> reviews;
		CopyResult copy;
		Content.Origin origin;
		String note;

		FakeVersions() {
			super(null, null, null, null, null, null, null, null, null, org.mockito.Mockito.mock(app.adcheck.shared.application.port.AiUsageStore.class));
		}

		@Override
		Content find(UserId user, UUID id) {
			return new Content(id, UUID.randomUUID(), 1, null, Samples.productIntro(), List.of(), true,
					List.of(), 0L, null, Content.Origin.GENERATE, null, null, null);
		}

		@Override
		Source source(UserId user, Content c) {
			return new Source(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx());
		}

		@Override
		Saved save(UserId user, Content prev, Source src, CopyResult copy, List<ReviewRound> reviews,
				List<LlmUsage> usages, Content.Origin origin, String note, PhotoPlan photoPlan) {
			saves++;
			this.reviews = reviews;
			this.copy = copy;
			this.origin = origin;
			this.note = note;
			return saved;
		}
	}
}
