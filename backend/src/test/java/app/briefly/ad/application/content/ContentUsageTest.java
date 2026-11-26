package app.briefly.ad.application.content;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import app.briefly.ad.application.paint.CardMaker;
import app.briefly.ad.application.photo.CardImages;
import app.briefly.ad.application.port.ContentFiles;
import app.briefly.ad.application.port.ContentStore;
import app.briefly.ad.application.port.RenderException;
import app.briefly.ad.domain.Content;
import app.briefly.ad.domain.TemplateType;
import app.briefly.shared.application.port.AiUsageStore;
import app.briefly.shared.application.port.UnitOfWork;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.ai.AiUsageEntry.Outcome;
import app.briefly.shared.domain.ai.LlmUsage;
import app.briefly.shared.domain.ai.Stage;
import app.briefly.support.Samples;

/** 편집은 이전 버전의 호출을 다시 세지 않고 이번 호출만 기록한다. */
class ContentUsageTest {
	@Test void successfulEditRecordsOnlyNewCalls() { save(false); }
	@Test void failedRenderRetainsNewCalls() { save(true); }

	void save(boolean failed) {
		var user = new UserId(UUID.randomUUID());
		var requestId = UUID.randomUUID();
		var oldId = UUID.randomUUID();
		var newId = UUID.randomUUID();
		var old = new LlmUsage(Stage.COPY, "old", 100, 100, BigDecimal.ZERO, 100);
		var fresh = new LlmUsage(Stage.REVIEW, "new", 10, 10, BigDecimal.ZERO, 10);
		var prev = new Content(oldId, requestId, 1, null, Samples.productIntro(), List.of(), true,
			List.of(old), 100L, null, Content.Origin.GENERATE, null, null, null);
		var usage = mock(AiUsageStore.class);
		var contents = mock(ContentStore.class);
		var maker = mock(CardMaker.class);
		if (failed) when(maker.make(any(), any(), any(), any(), any())).thenThrow(new RenderException("실패"));
		else when(maker.make(any(), any(), any(), any(), any())).thenReturn(new CardMaker.Made(List.of(), null));
		var images = mock(CardImages.class);
		when(images.renderInput(any(), any(), any(), any(), any())).thenCallRealMethod();
		when(images.forCards(any(), any(), any(), anyBoolean())).thenReturn(new CardImages.CardPhotos(java.util.Map.of(), java.util.Set.of()));
		var work = new UnitOfWork() {
			public <T> T locked(UserId u, String scope, Supplier<T> action) { return action.get(); }
		};
		var versions = new ContentVersions(contents, null, null, maker, images, mock(ContentFiles.class), () -> 0, () -> newId, work, usage);
		Runnable action = () -> versions.save(user, prev,
			new ContentVersions.Source(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx()),
			Samples.productIntro(), List.of(), List.of(fresh), Content.Origin.EDIT, "수정", null);
		if (failed) assertThatThrownBy(action::run).isInstanceOf(RenderException.class);
		else action.run();
		verify(usage).recordEdit(user, requestId, failed ? oldId : newId, Samples.PRODUCT_ID,
			List.of(fresh), failed ? Outcome.FAILED : Outcome.SUCCEEDED);
		verifyNoMoreInteractions(usage);
	}
}
