package app.briefly.ad.application.paint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import app.briefly.ad.domain.look.CardStyle;

import org.junit.jupiter.api.Test;

import app.briefly.ad.domain.JobStage;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.render.CardDesign;
import app.briefly.ad.domain.render.RenderInput;
import app.briefly.ad.application.port.DesignerAi;
import app.briefly.ad.application.port.CardPainter;
import app.briefly.support.Samples;

/** 카드 만들기: AI 디자인 → 검사에 걸리면 한 번 고침 → 그래도 안 되면 기본 틀. 이전 디자인이 있으면 그대로 쓴다. */
class CardMakerTest {

	final CardPainter renderer = mock(CardPainter.class);
	final DesignerAi designer = mock(DesignerAi.class);
	final RenderInput in = new RenderInput(Samples.productIntro(), Samples.brand(), Samples.product(), Map.of(), null);
	final CardDesign design = new CardDesign("d", "", List.of(new CardDesign.Card(1, "<h1 data-slot=\"title\"></h1>")));
	final List<byte[]> jpegs = List.of(new byte[] { 1 });
	final List<byte[]> template = List.of(new byte[] { 2 });

	CardMaker.Made make(boolean ai, CardDesign reuse) {
		return new CardMaker(renderer, designer, ai).make(in, Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), reuse,
				new ArrayList<>());
	}

	@Test
	void stylePresetStillAsksDesignAiAndKeepsItsTemplateAsFallback() {
		var options = new RenderInput.Options(RenderInput.TextLayout.AUTO, true, Set.of(), null, null, null, CardStyle.PREMIUM);
		var styled = new RenderInput(in.copy(), in.brand(), in.product(), in.cardPhotos(), in.logo(), 0, false, options);
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		when(designer.design(any(), any(), any(), any())).thenReturn(design);
		when(renderer.renderDesigned(styled, design)).thenReturn(new CardPainter.Designed(jpegs, Map.of()));
		var result = new CardMaker(renderer, designer, true).make(styled, brief, Samples.ctx(), null, new ArrayList<>());
		assertThat(result.jpegs()).isSameAs(jpegs);
		assertThat(result.design()).isSameAs(design);
		// AI 디자인을 받지 못하면 고른 분위기의 기본 틀로 그린다
		when(designer.design(any(), any(), any(), any())).thenReturn(null);
		when(renderer.render(styled)).thenReturn(template);
		var fallback = new CardMaker(renderer, designer, true).make(styled, brief, Samples.ctx(), null, new ArrayList<>());
		assertThat(fallback.jpegs()).isSameAs(template);
		assertThat(fallback.design()).isNull();
	}

	@Test
	void photoOnlyNeverDesignsEvenWhenAiDesignIsEnabled() {
		when(renderer.render(in)).thenReturn(template);
		var result = new CardMaker(renderer, designer, true).make(in, Samples.brief(TemplateType.PHOTO_ONLY),
				Samples.ctx(), design, new ArrayList<>());
		assertThat(result.design()).isNull();
		assertThat(result.jpegs()).isSameAs(template);
		org.mockito.Mockito.verifyNoInteractions(designer);
	}

    @Test
    void mixedNeverCallsAiDesignEvenWhenEnabledAndReusing() {
        when(renderer.render(in)).thenReturn(template);
        var result = new CardMaker(renderer, designer, true).make(in, Samples.brief(TemplateType.MIXED), Samples.ctx(), design, new ArrayList<>());
        assertThat(result.design()).isNull();
        assertThat(result.jpegs()).isSameAs(template);
        org.mockito.Mockito.verifyNoInteractions(designer);
    }

	@Test
	void passingDesignIsUsedAndKept() {
		when(designer.design(any(), any(), any(), any())).thenReturn(design);
		when(renderer.renderDesigned(in, design)).thenReturn(new CardPainter.Designed(jpegs, Map.of()));
		var made = make(true, null);
		assertThat(made.jpegs()).isSameAs(jpegs);
		assertThat(made.design()).isSameAs(design);
		verify(renderer, never()).render(any());
	}

	@Test
	void flaggedDesignIsFixedOnceThenFallsBackToTemplate() {
		var flagged = new CardPainter.Designed(List.of(), Map.of(1, List.of("글자가 칸을 넘칩니다")));
		when(designer.design(any(), any(), any(), any())).thenReturn(design);
		when(designer.fix(any(), any(), any(), any(), anyMap(), any())).thenReturn(design);
		when(renderer.renderDesigned(in, design)).thenReturn(flagged);
		when(renderer.render(in)).thenReturn(template);
		var made = make(true, null);
		assertThat(made.jpegs()).isSameAs(template);
		assertThat(made.design()).isNull();
		verify(designer).fix(any(), any(), any(), any(), anyMap(), any());
	}

	@Test
	void previousDesignIsReusedWithoutAskingAgain() {
		when(renderer.renderDesigned(in, design)).thenReturn(new CardPainter.Designed(jpegs, Map.of()));
		assertThat(make(true, design).design()).isSameAs(design);
		verify(designer, never()).design(any(), any(), any(), any());
	}

	@Test
	void progressShowsDesignThenRenderOnlyWhenDesigning() {
		when(designer.design(any(), any(), any(), any())).thenReturn(design);
		when(renderer.renderDesigned(in, design)).thenReturn(new CardPainter.Designed(jpegs, Map.of()));
		when(renderer.render(in)).thenReturn(template);
		var stages = new ArrayList<JobStage>();
		var maker = new CardMaker(renderer, designer, true);
		maker.make(in, Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), null, new ArrayList<>(), stages::add);
		assertThat(stages).containsExactly(JobStage.DESIGN, JobStage.RENDER);
		// 이전 디자인을 다시 쓰거나 AI 디자인을 끄면 디자인 단계가 없다
		stages.clear();
		maker.make(in, Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), design, new ArrayList<>(), stages::add);
		assertThat(stages).containsExactly(JobStage.RENDER);
		stages.clear();
		new CardMaker(renderer, designer, false).make(in, Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), null,
				new ArrayList<>(), stages::add);
		assertThat(stages).containsExactly(JobStage.RENDER);
	}

	@Test
	void noDesignOrFeatureOffUsesTemplate() {
		when(designer.design(any(), any(), any(), any())).thenReturn(null);
		when(renderer.render(in)).thenReturn(template);
		assertThat(make(true, null).jpegs()).isSameAs(template);
		assertThat(make(false, null).jpegs()).isSameAs(template);
	}
}
