package app.adcheck.page.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.adapter.out.ai.PagePrompts;
import app.adcheck.page.adapter.out.ai.PageWriter;
import app.adcheck.page.application.port.PageFiles;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageExport;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.Section;
import app.adcheck.page.domain.SectionKind;
import app.adcheck.page.domain.StockPhoto;
import app.adcheck.shared.domain.UserId;
import app.adcheck.support.DemoLlmClient;
import app.adcheck.support.DemoStockPhotos;
import app.adcheck.support.Samples;

class BlogPhotosTest {
	private final JsonMapper mapper = JsonMapper.builder().build();
	private final List<String> searches = new ArrayList<>();
	private final BlogPhotos photos = new BlogPhotos(query -> {
		searches.add(query);
		return new DemoStockPhotos().search(query);
	});

	private static Section section(SectionKind kind, String scene) {
		return new Section(kind, null, null, List.of(Block.text("산책하는 아침")), scene, null);
	}

	@Test
	void onlySurvivingSectionsConsumeAnalyzedSellerPhotosInOrder() {
		var pending = new ProductSheet.Photo(UUID.randomUUID(), "pending", "image/jpeg", true);
		var cover = new ProductSheet.Photo(UUID.randomUUID(), "cover", "image/jpeg");
		var second = new ProductSheet.Photo(UUID.randomUUID(), "second", "image/jpeg");
		var sample = Samples.sheet();
		var catalog = mock(ProductSheets.class);
		when(catalog.sheet(any(), any())).thenReturn(new ProductSheet(sample.brand(), sample.product(), sample.facts(),
				List.of(pending, cover, second)));
		var ai = new MakePageTest.FakeAi();
		var body = section(SectionKind.BODY, "sunlit forest");
		ai.written = new PageDraft("산책", List.of(
				section(SectionKind.INTRO, "morning sunlight").withBlocks(List.of(Block.text("잘못된 글", List.of("없음")))),
				body.withPhoto(UUID.randomUUID()), body, section(SectionKind.CLOSING, "evening lake")));
		var user = new UserId(UUID.randomUUID());
		var store = new MakePageTest.MemoryStore();
		var page = Page.requested(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, PageKind.BLOG, PageOptions.defaults());
		store.insert(user, page);
		var maker = new MakePage(store, catalog, ai, new PageImages(s -> List.of(), mock(PageFiles.class)), new MakePageTest.Usages(), photos);
		var done = maker.make(user, page.id(), stage -> {});
		assertThat(done.draft().sections()).extracting(Section::photoId).containsExactly(cover.id(), second.id(), null);
		assertThat(searches).containsExactly("evening lake");
		assertThat(done.draft().sections().getLast().stockPhoto().stock()).isTrue();
		assertThat(new PageQueries(store, catalog).get(user, page.id()).photoPaths().keySet()).containsExactly(cover.id(), second.id());
	}

	@Test
	void noFirstIntroHeroProductOrUnknownSceneAndNoDuplicates() {
		var body = section(SectionKind.BODY, "sunlit forest");
		var draft = new PageDraft("글", List.of(body, section(SectionKind.INTRO, "summer sky"),
				section(SectionKind.HERO, "quiet beach"), body.withPhoto(UUID.randomUUID()), section(SectionKind.BODY, "Brand bag"),
				body, section(SectionKind.CLOSING, "sunlit forest")));
		var filled = photos.fill(draft);
		assertThat(searches).containsExactly("sunlit forest", "sunlit forest");
		assertThat(filled.sections().subList(0, 5)).extracting(Section::stockPhoto).containsOnlyNulls();
		assertThat(filled.sections().subList(5, 7)).extracting(s -> s.stockPhoto().providerPhotoId()).doesNotHaveDuplicates();
		assertThat(filled.text()).isEqualTo(draft.text());
		assertThat(photos.another(filled, 5).orElseThrow()).isNotIn(filled.sections().get(5).stockPhoto(), filled.sections().get(6).stockPhoto());
		assertThat(photos.another(filled, 3)).isEmpty();
		assertThat(BlogPhotos.scene("summer sky", "Summer", "제품")).isNull();
		assertThat(BlogPhotos.scene("brand bag", "브랜드", "제품")).isNull();
		assertThat(BlogPhotos.scene(" Sunlit Forest ", "브랜드", "제품")).isEqualTo("sunlit forest");
	}

	@Test
	void readsDemoQueriesAndPersistsAttributionWithoutSendingItToTextChecks() {
		var ai = new PageWriter(new DemoLlmClient(), new PagePrompts(), mapper);
		var draft = ai.write(PageKind.BLOG, Samples.sheet(), PageOptions.defaults()).draft();
		assertThat(draft.sections()).allSatisfy(s -> assertThat(s.sceneQuery()).isNotBlank());
		var filled = photos.fill(draft);
		assertThat(filled.sections().get(1).stockPhoto().imageUrl()).startsWith("/examples/photos/");
		assertThat(mapper.readValue(mapper.writeValueAsString(filled), PageDraft.class)).isEqualTo(filled);
		var old = mapper.readValue("""
				{"title":"예전 글","sections":[{"kind":"BODY","heading":null,"photoId":null,"blocks":[]}]}
				""", PageDraft.class);
		assertThat(old.sections().getFirst().stockPhoto()).isNull();
		assertThat(photos.fill(old)).isEqualTo(old);
	}

	@Test
	void movingOrRemovingTheFirstSectionNeverMakesAStockCover() {
		var body = section(SectionKind.BODY, "sunlit forest");
		var filled = photos.fill(new PageDraft("글", List.of(body, body)));
		assertThat(filled.sections().get(1).stockPhoto()).isNotNull();
		assertThat(filled.reordered(List.of(1, 0)).orElseThrow().sections().getFirst().stockPhoto()).isNull();
		assertThat(filled.withoutSection(0).sections().getFirst().stockPhoto()).isNull();
		assertThat(filled.withoutBlock(0, 0).sections().getFirst().stockPhoto()).isNull();
		assertThat(filled.withBlock(1, 0, Block.text("고친 글")).sections().get(1).stockPhoto()).isNotNull();
	}

	@Test
	void exportsProductAndStockWithLinkedEscapedCredits() {
		var stock = new StockPhoto("Pexels", "7", "Kim [봄] & <A>", "https://www.pexels.com/@kim",
				"https://www.pexels.com/photo/7/", "https://images.pexels.com/photos/7/a.jpg?w=1&h=2", true);
		var draft = new PageDraft("글", List.of(section(SectionKind.INTRO, null).withPhoto(UUID.randomUUID()),
				section(SectionKind.BODY, "sunlit forest").withStock(stock)));
		var md = PageExport.Format.MD.write(PageKind.BLOG, draft, null, s -> s.photoId() == null ? null : "/photo?x=1&sig=2");
		var html = PageExport.Format.HTML.write(PageKind.BLOG, draft, null, s -> s.photoId() == null ? null : "/photo?x=1&sig=2");
		assertThat(md).contains("![제품 사진](/photo?x=1&sig=2)", "[![참고 이미지](" + stock.imageUrl() + ")](" + stock.photoPageUrl() + ")",
				"참고 이미지 · 사진: [Kim \\[봄\\] &amp; &lt;A&gt;](" + stock.photographerUrl() + ") / [Pexels](https://www.pexels.com/)");
		assertThat(html).contains("src=\"/photo?x=1&amp;sig=2\"", "a.jpg?w=1&amp;h=2", "<figcaption>참고 이미지 · 사진: ",
				"Kim [봄] &amp; &lt;A&gt;</a> / <a href=\"https://www.pexels.com/\">Pexels</a>", stock.photographerUrl(), stock.photoPageUrl());
		assertThat(md + html).doesNotContain("sunlit forest", "<A>");
	}
}
