package app.adcheck.catalog.application;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.catalog.application.port.PhotoKindAi;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.PhotoFocus;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.Samples;

/** 사진 종류는 AI가 붙이고, AI가 실패하거나 이상한 답을 하면 기본 규칙으로. 사용량은 한 번 기록한다. */
class PhotoKindFinderTest {
	final PhotoKindAi ai = mock(PhotoKindAi.class);
	final AiUsageStore usage = mock(AiUsageStore.class);
	final UserId user = new UserId(UUID.randomUUID());
	final PhotoKindFinder finder = new PhotoKindFinder(ai, usage);
	final LlmUsage call = new LlmUsage(Stage.PHOTO_KIND, "test", 300, 1, BigDecimal.ZERO, 5);
	final List<Asset> one = List.of(new Asset(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, Asset.Kind.PRODUCT, "a", "image/jpeg", "a"));

	@Test void usesTheAiAnswerForEachKind() {
		for (var kind : List.of(Asset.Kind.PRODUCT, Asset.Kind.DETAIL, Asset.Kind.SCENE)) {
			when(ai.judge(any(), any())).thenReturn(new PhotoKindAi.Judged(Optional.of(kind), List.of(call)));
			assertThat(finder.find(user, Samples.PRODUCT_ID, new byte[] { 1 }, "image/jpeg", one)).isEqualTo(kind);
		}
		verify(usage, times(3)).record(user, null, null, Samples.PRODUCT_ID, List.of(call), Outcome.SUCCEEDED);
	}

	@Test void returnsFocusTogetherWithKindInOneCall() {
		var focus = new PhotoFocus(0.1, 0.2, 0.4, 0.5);
		when(ai.judge(any(), any())).thenReturn(new PhotoKindAi.Judged(Optional.of(Asset.Kind.PRODUCT), focus, List.of(call)));
		assertThat(finder.analyze(user, Samples.PRODUCT_ID, new byte[] { 1 }, "image/jpeg", one))
				.isEqualTo(new PhotoKindFinder.Found(Asset.Kind.PRODUCT, focus));
		verify(ai, times(1)).judge(any(), any());
	}

	@Test void unclearAnswerFallsBackToTheDefaultRuleButStillRecordsUsage() {
		when(ai.judge(any(), any())).thenReturn(new PhotoKindAi.Judged(Optional.empty(), List.of(call)));
		// 첫 사진은 제품 전체, 그다음은 사용 장면·디테일 중 적은 쪽
		assertThat(finder.find(user, Samples.PRODUCT_ID, new byte[] { 1 }, "image/jpeg", List.of())).isEqualTo(Asset.Kind.PRODUCT);
		assertThat(finder.find(user, Samples.PRODUCT_ID, new byte[] { 1 }, "image/jpeg", one)).isEqualTo(Asset.Kind.SCENE);
		verify(usage, times(2)).record(user, null, null, Samples.PRODUCT_ID, List.of(call), Outcome.SUCCEEDED);
	}

	@Test void aiFailureNeverBlocksTheUpload() {
		when(ai.judge(any(), any())).thenThrow(new PhotoKindAi.Failed(new IllegalStateException("시간 초과"), List.of(call)));
		assertThat(finder.find(user, Samples.PRODUCT_ID, new byte[] { 1 }, "image/jpeg", one)).isEqualTo(Asset.Kind.SCENE);
		verify(usage).record(user, null, null, Samples.PRODUCT_ID, List.of(call), Outcome.FAILED);

		reset(ai);
		when(ai.judge(any(), any())).thenThrow(new IllegalStateException("뜻밖의 오류"));
		assertThat(finder.find(user, Samples.PRODUCT_ID, new byte[] { 1 }, "image/jpeg", List.of())).isEqualTo(Asset.Kind.PRODUCT);
	}
}
