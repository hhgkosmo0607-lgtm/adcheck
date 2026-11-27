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
import app.briefly.ad.domain.context.AdFact;
import app.briefly.ad.domain.context.RetiredFact;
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

	@Test
	void replacedFactAsksOnlyForTheNewValueNotForAMissingNumber() {
		AdContext ctx = Samples.ctx();
		var old = ctx.facts().get(0);
		var now = new AdFact(UUID.randomUUID(), "fact_09", "보온 24시간", "새 시험 성적서");
		// fact_01(보온 12시간)이 fact_09(보온 24시간)로 바뀌었다. 글은 아직 fact_01을 근거로 달고 12시간이라고 쓴다
		var facts = new java.util.ArrayList<>(ctx.facts().subList(1, ctx.facts().size()));
		facts.add(now);
		when(catalog.context(any(), any())).thenReturn(new AdContext(ctx.brand(), ctx.product(), facts, ctx.assets(), ctx.products(), ctx.materials()));
		when(catalog.retiredFacts(any(), any())).thenReturn(List.of(new RetiredFact(old, now)));
		Page page = passedPage();
		assertThatThrownBy(() -> queries.export(USER, page.id(), "md", path -> path)).isInstanceOf(ConflictException.class);
		// 숫자만 새 값으로 고치면 되게, 없는 번호로는 막지 않는다
		assertThat(store.pages.get(page.id()).report().failures()).extracting(f -> f.rule()).contains(Rule.RETIRED_VALUE).doesNotContain(Rule.UNKNOWN_FACT);
		// 새 값으로 고친 글은 옛 번호를 달고 있어도 통과한다
		var fixed = new PageDraft("온기로 텀블러 이야기", List.of(new Section(SectionKind.BODY, "본문", null,
				List.of(new Block(BlockType.TEXT, "아침에 담은 커피가 24시간 뒤에도 따뜻해요.", List.of("fact_01"))))));
		var materials = PageMaterials.of(catalog.context(USER, page.productId()), page.options(), catalog.retiredFacts(USER, page.productId()));
		assertThat(materials.check(fixed, page.locale()).passed()).isTrue();
	}
}
