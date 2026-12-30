package app.adcheck.page.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.application.port.PageFiles;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.BlockType;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.PageReport;
import app.adcheck.page.domain.Rule;
import app.adcheck.page.domain.Section;
import app.adcheck.page.domain.SectionKind;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.error.ConflictException;
import app.adcheck.shared.domain.error.NotFoundException;
import app.adcheck.support.Samples;

/** 내보내기는 저장해 둔 검수 결과를 믿지 않고 지금 사실로 다시 본다. */
class PageQueriesTest {

	private static final UserId USER = new UserId(UUID.randomUUID());

	private final MakePageTest.MemoryStore store = new MakePageTest.MemoryStore();
	private final ProductSheets catalog = mock(ProductSheets.class);
	private final PageQueries queries = new PageQueries(store, catalog);

	private PageDraft draft() {
		return new PageDraft("온기로 텀블러 이야기", List.of(new Section(SectionKind.BODY, "본문", null,
				List.of(new Block(BlockType.TEXT, "아침에 담은 커피가 12시간 뒤에도 따뜻해요.", List.of("fact_01"))))));
	}

	private Page passedPage() {
		Page page = Page.requested(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, PageKind.BLOG, PageOptions.defaults())
				.finished(draft(), PageReport.NONE, List.of(), List.of());
		store.insert(USER, page);
		return page;
	}

	@Test
	void exportsWhenTheFactsStillBackTheText() {
		when(catalog.sheet(any(), any())).thenReturn(Samples.sheet());
		Page page = passedPage();
		assertThat(queries.export(USER, page.id(), "md", path -> path).content()).contains("12시간");
	}

	@Test
	void factChangedAfterMakingBlocksExportAndSavesTheNewReport() {
		ProductSheet ctx = Samples.sheet();
		// 글을 만든 뒤 근거 사실이 사라졌다
		when(catalog.sheet(any(), any())).thenReturn(new ProductSheet(ctx.brand(), ctx.product(), List.of(), ctx.photos()));
		Page page = passedPage();
		assertThatThrownBy(() -> queries.export(USER, page.id(), "md", path -> path)).isInstanceOf(ConflictException.class);
		assertThat(store.pages.get(page.id()).report().failures()).extracting(f -> f.rule()).contains(Rule.UNKNOWN_FACT);
		assertThat(store.pages.get(page.id()).exportable()).isFalse();
	}

	private Page detailPage() {
		Page page = Page.requested(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, PageKind.DETAIL, PageOptions.defaults())
				.finished(draft(), PageReport.NONE, List.of(), List.of("before.jpg"));
		store.insert(USER, page);
		return page;
	}

	@Test
	void failedExportCannotRestoreAnOlderDraftAndImages() {
		Page before = detailPage();
		var edited = before.edited(new PageDraft("고친 글", before.draft().sections()), PageReport.NONE, List.of("after.jpg"));
		var ctx = Samples.sheet();
		when(catalog.sheet(any(), any())).thenAnswer(call -> {
			// 내보내기가 글을 읽은 뒤 다른 요청이 고치기를 마쳤다
			store.save(USER, edited);
			return new ProductSheet(ctx.brand(), ctx.product(), List.of(), ctx.photos());
		});
		assertThatThrownBy(() -> queries.export(USER, before.id(), "html", path -> path)).isInstanceOf(ConflictException.class);
		assertThat(store.find(USER, before.id())).contains(edited);
	}

	@Test
	void deletedWhileDrawingReturnsNotFoundAndDiscardsNewImages() {
		Page page = detailPage();
		when(catalog.sheet(any(), any())).thenReturn(Samples.sheet());
		var files = mock(PageFiles.class);
		when(files.write(any(), any(), any())).thenReturn(List.of("new.jpg"));
		var edit = new EditPage(store, catalog, new PageImages(sheet -> {
			store.delete(USER, page.id());
			return List.of(new byte[] { 1 });
		}, files), new BlogPhotos(query -> List.of()));
		assertThatThrownBy(() -> edit.edit(USER, page.id(), 0, 0, "따뜻한 커피", false))
				.isInstanceOf(NotFoundException.class).hasMessageContaining("글");
		verify(files).delete(List.of("new.jpg"));
		assertThat(store.find(USER, page.id())).isEmpty();
	}

	@Test
	void replacedFactAsksOnlyForTheNewValueNotForAMissingNumber() {
		ProductSheet ctx = Samples.sheet();
		var old = ctx.facts().get(0);
		var now = new ProductSheet.Fact(UUID.randomUUID(), "fact_09", "보온 24시간", "새 시험 성적서");
		// fact_01(보온 12시간)이 fact_09(보온 24시간)로 바뀌었다. 글은 아직 fact_01을 근거로 달고 12시간이라고 쓴다
		var facts = new java.util.ArrayList<>(ctx.facts().subList(1, ctx.facts().size()));
		facts.add(now);
		when(catalog.sheet(any(), any())).thenReturn(new ProductSheet(ctx.brand(), ctx.product(), facts, ctx.photos()));
		when(catalog.retiredFacts(any(), any())).thenReturn(List.of(new ProductSheet.RetiredFact(old, now)));
		Page page = passedPage();
		assertThatThrownBy(() -> queries.export(USER, page.id(), "md", path -> path)).isInstanceOf(ConflictException.class);
		// 숫자만 새 값으로 고치면 되게, 없는 번호로는 막지 않는다
		assertThat(store.pages.get(page.id()).report().failures()).extracting(f -> f.rule()).contains(Rule.RETIRED_VALUE).doesNotContain(Rule.UNKNOWN_FACT);
		// 새 값으로 고친 글은 옛 번호를 달고 있어도 통과한다
		var fixed = new PageDraft("온기로 텀블러 이야기", List.of(new Section(SectionKind.BODY, "본문", null,
				List.of(new Block(BlockType.TEXT, "아침에 담은 커피가 24시간 뒤에도 따뜻해요.", List.of("fact_01"))))));
		var materials = PageMaterials.of(catalog.sheet(USER, page.productId()), page.options(), catalog.retiredFacts(USER, page.productId()));
		assertThat(materials.check(fixed, page.locale()).passed()).isTrue();
	}

	@Test
	void editingAFeatureIntoAPriceDoesNotKeepTheOldGround() {
		when(catalog.sheet(any(), any())).thenReturn(Samples.sheet());
		var page = passedPage();
		var edit = new EditPage(store, catalog, mock(PageImages.class), new BlogPhotos(query -> List.of()));
		var edited = edit.edit(USER, page.id(), 0, 0, "가격은 29,000원이에요.", false);
		assertThat(edited.draft().block(0, 0).orElseThrow().factIds()).isEmpty();
		assertThat(edited.report().passed()).isTrue();
	}

	@Test
	void readingAnOldPostCorrectsOnlyTheDisplayedGrounds() {
		when(catalog.sheet(any(), any())).thenReturn(Samples.sheet());
		var page = passedPage();
		var draft = page.draft().withBlock(0, 0, Block.text("가격은 29,000원이에요.", List.of("fact_01")));
		var original = page.edited(draft, page.report(), page.images());
		store.save(USER, original);
		assertThat(queries.get(USER, page.id()).page().draft().block(0, 0).orElseThrow().factIds()).isEmpty();
		assertThat(store.find(USER, page.id())).contains(original);
	}
}
