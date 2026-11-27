package app.briefly.page.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.briefly.ad.application.port.CatalogReader;
import app.briefly.ad.domain.context.AdContext;
import app.briefly.page.domain.Block;
import app.briefly.page.domain.BlockType;
import app.briefly.page.domain.Page;
import app.briefly.page.domain.PageDraft;
import app.briefly.page.domain.PageKind;
import app.briefly.page.domain.PageOptions;
import app.briefly.page.domain.PageReport;
import app.briefly.page.domain.Rule;
import app.briefly.page.domain.Section;
import app.briefly.page.domain.SectionKind;
import app.briefly.shared.domain.UserId;
import app.briefly.shared.domain.error.ConflictException;
import app.briefly.support.Samples;

/** 내보내기는 저장해 둔 검수 결과를 믿지 않고 지금 사실로 다시 본다. */
class PageQueriesTest {

	private static final UserId USER = new UserId(UUID.randomUUID());

	private final MakePageTest.MemoryStore store = new MakePageTest.MemoryStore();
	private final CatalogReader catalog = mock(CatalogReader.class);
	private final PageQueries queries = new PageQueries(store, catalog);

	private Page passedPage() {
		var draft = new PageDraft("온기로 텀블러 이야기", List.of(new Section(SectionKind.BODY, "본문", null,
				List.of(new Block(BlockType.TEXT, "아침에 담은 커피가 12시간 뒤에도 따뜻해요.", List.of("fact_01"))))));
		Page page = Page.requested(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, PageKind.BLOG, new PageOptions(true, null, null))
				.finished(draft, PageReport.NONE, List.of(), List.of());
		store.insert(USER, page);
		return page;
	}

	@Test
	void exportsWhenTheFactsStillBackTheText() {
		when(catalog.context(any(), any())).thenReturn(Samples.ctx());
		Page page = passedPage();
		assertThat(queries.export(USER, page.id(), "md", path -> path).content()).contains("12시간");
	}

	@Test
	void factChangedAfterMakingBlocksExportAndSavesTheNewReport() {
		AdContext ctx = Samples.ctx();
		// 글을 만든 뒤 근거 사실이 사라졌다
		when(catalog.context(any(), any())).thenReturn(new AdContext(ctx.brand(), ctx.product(), List.of(), ctx.assets(), ctx.products(), ctx.materials()));
		Page page = passedPage();
		assertThatThrownBy(() -> queries.export(USER, page.id(), "md", path -> path)).isInstanceOf(ConflictException.class);
		assertThat(store.pages.get(page.id()).report().failures()).extracting(f -> f.rule()).contains(Rule.UNKNOWN_FACT);
		assertThat(store.pages.get(page.id()).exportable()).isFalse();
	}
}
