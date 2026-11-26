package app.briefly.page.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.briefly.shared.domain.ProductSpecs;

/** 구역 정리(순서·코드가 채우는 구역·사진 붙이기)와 내보내기. */
class PageAssemblyTest {

	private static final PageAssembly.Product PRODUCT = new PageAssembly.Product("온기로 텀블러", "29,000원", "https://example.com/shop",
			new ProductSpecs(List.of(new ProductSpecs.SpecLine("용량", "480ml"), new ProductSpecs.SpecLine("소재", "스테인리스"))));

	private static Section section(SectionKind kind, String heading) {
		return new Section(kind, heading, null, List.of(BlockType.TEXT.of(heading + " 글")));
	}

	@Test
	void detailGetsCodeFilledSectionsOrderAndPhotos() {
		UUID first = UUID.randomUUID(), second = UUID.randomUUID();
		var written = new PageDraft("온기로", List.of(section(SectionKind.HOWTO, "사용법"), section(SectionKind.FEATURE, "특징1"),
				section(SectionKind.HERO, "대표"), section(SectionKind.FEATURE, "특징2"), section(SectionKind.FEATURE, "특징3"),
				section(SectionKind.PURCHASE, "AI가 쓴 구매 안내"), section(SectionKind.BODY, "블로그 구역")));
		var draft = PageAssembly.arrange(PageKind.DETAIL, written, PRODUCT, true, List.of(first, second));
		assertThat(draft.sections()).extracting(Section::kind).containsExactly(SectionKind.HERO, SectionKind.FEATURE, SectionKind.FEATURE,
				SectionKind.FEATURE, SectionKind.SPECS, SectionKind.HOWTO, SectionKind.PURCHASE);
		// 대표가 첫 사진, 특징이 남은 사진을 차례로. 모자라면 사진 없이
		assertThat(draft.sections()).extracting(Section::photoId).containsExactly(first, second, null, null, null, null, null);
		assertThat(draft.sections().get(4).blocks()).extracting(Block::text).containsExactly("용량|480ml", "소재|스테인리스");
		// 구매 안내는 AI 글이 아니라 제품 정보로 채운다
		assertThat(draft.sections().getLast().blocks()).extracting(Block::text)
				.containsExactly("제품|온기로 텀블러", "가격|29,000원", "구매처|https://example.com/shop");
	}

	@Test
	void priceCanBeLeftOutAndBlogHasNoCodeSections() {
		var noPrice = PageAssembly.arrange(PageKind.DETAIL, new PageDraft("온기로", List.of(section(SectionKind.HERO, "대표"))),
				new PageAssembly.Product("온기로", "29,000원", null, null), false, List.of());
		assertThat(noPrice.sections()).extracting(Section::kind).containsExactly(SectionKind.HERO, SectionKind.PURCHASE);
		assertThat(noPrice.sections().getLast().blocks()).extracting(Block::text).containsExactly("제품|온기로");
		var blog = PageAssembly.arrange(PageKind.BLOG, new PageDraft("온기로", List.of(section(SectionKind.CLOSING, "끝"),
				section(SectionKind.INTRO, "시작"), section(SectionKind.FEATURE, "상세 구역"))), PRODUCT, true, List.of(UUID.randomUUID()));
		assertThat(blog.sections()).extracting(Section::kind).containsExactly(SectionKind.INTRO, SectionKind.CLOSING);
		assertThat(blog.sections()).extracting(Section::photoId).containsOnlyNulls();
	}

	@Test
	void unknownNamesFromAiFallBackToMiddleSection() {
		assertThat(SectionKind.read("hero", PageKind.DETAIL)).isEqualTo(SectionKind.HERO);
		assertThat(SectionKind.read("INTRO", PageKind.DETAIL)).isEqualTo(SectionKind.FEATURE);
		assertThat(SectionKind.read(null, PageKind.BLOG)).isEqualTo(SectionKind.BODY);
		assertThat(BlockType.read("bullet")).isEqualTo(BlockType.BULLET);
		assertThat(BlockType.read("SPEC_ROW")).isEqualTo(BlockType.TEXT);
		assertThat(BlockType.read("표")).isEqualTo(BlockType.TEXT);
	}

	@Test
	void editingKeepsOtherBlocksAndRemovesEmptiedSection() {
		var draft = new PageDraft("온기로", List.of(section(SectionKind.INTRO, "시작"),
				new Section(SectionKind.BODY, "본문", null, List.of(BlockType.TEXT.of("하나"), BlockType.TEXT.of("둘")))));
		assertThat(draft.withBlock(1, 0, BlockType.TEXT.of("고침")).sections().get(1).blocks()).extracting(Block::text).containsExactly("고침", "둘");
		assertThat(draft.withoutBlock(1, 0).sections().get(1).blocks()).extracting(Block::text).containsExactly("둘");
		assertThat(draft.withoutBlock(0, 0).sections()).extracting(Section::kind).containsExactly(SectionKind.BODY);
		assertThat(draft.block(1, 5)).isEmpty();
		assertThat(draft.block(-1, 0)).isEmpty();
	}

	@Test
	void blogExportsAsMarkdownAndSimpleHtml() {
		var draft = new PageDraft("온기로 <텀블러>", List.of(new Section(SectionKind.BODY, "오래 따뜻하게", null, List.of(
				BlockType.TEXT.of("12시간 뒤에도 따뜻해요."), BlockType.BULLET.of("가벼워요"), BlockType.BULLET.of("새지 않아요"),
				BlockType.NOTICE.of("뜨거운 음료는 조심하세요"), BlockType.row("용량", "480ml")))));
		assertThat(PageExport.markdown(draft)).isEqualTo("""
				# 온기로 <텀블러>

				## 오래 따뜻하게

				12시간 뒤에도 따뜻해요.

				- 가벼워요
				- 새지 않아요

				> 뜨거운 음료는 조심하세요

				- **용량**: 480ml
				""");
		String html = PageExport.Format.HTML.write(PageKind.BLOG, draft, null, s -> null);
		assertThat(html).contains("<h2>온기로 &lt;텀블러&gt;</h2>", "<h2>오래 따뜻하게</h2>", "<p>12시간 뒤에도 따뜻해요.</p>",
				"<ul>\n<li>가벼워요</li>\n<li>새지 않아요</li>\n</ul>", "<p><strong>뜨거운 음료는 조심하세요</strong></p>",
				"<li><strong>용량</strong> 480ml</li>");
		// 붙여 넣기용이라 단순 태그만 쓴다
		assertThat(html.replaceAll("</?(h2|p|ul|li|strong)>", "")).doesNotContain("<");
	}

	@Test
	void detailExportsAsOneInlineStyledBlock() {
		UUID photo = UUID.randomUUID();
		var draft = new PageDraft("온기로", List.of(new Section(SectionKind.HERO, null, photo, List.of(BlockType.TEXT.of("소개 <b>글</b>"))),
				new Section(SectionKind.PURCHASE, "구매 안내", null, List.of(BlockType.row("구매처", "https://example.com/shop")))));
		String html = PageExport.Format.HTML.write(PageKind.DETAIL, draft, "#E8A87C", s -> s.photoId() == null ? null : "https://cdn.example/p.jpg");
		assertThat(html).startsWith("<div style=\"max-width:860px").contains("<img src=\"https://cdn.example/p.jpg\"", "#E8A87C",
				"소개 &lt;b&gt;글&lt;/b&gt;", "<a href=\"https://example.com/shop\"").doesNotContain("<style", "class=");
		assertThat(PageExport.Format.read("HTML")).isEqualTo(PageExport.Format.HTML);
		assertThat(PageExport.Format.read("pdf")).isNull();
	}
}
