package app.adcheck.page.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.shared.domain.ProductLine;
import app.adcheck.shared.domain.ProductSpecs;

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
		var cover = UUID.randomUUID();
		var blog = PageAssembly.arrange(PageKind.BLOG, new PageDraft("온기로", List.of(section(SectionKind.CLOSING, "끝"),
				section(SectionKind.INTRO, "시작"), section(SectionKind.FEATURE, "상세 구역"))), PRODUCT, true, List.of(cover));
		assertThat(blog.sections()).extracting(Section::kind).containsExactly(SectionKind.INTRO, SectionKind.CLOSING);
		assertThat(blog.sections()).extracting(Section::photoId).containsExactly(cover, null);
	}

	@Test
	void clothingMovesSizeLinesToSizeTableAndUsesItsOrder() {
		var product = new PageAssembly.Product("데일리 셔츠", "39,000원", null, new ProductSpecs(List.of(
				new ProductSpecs.SpecLine("총장", "70cm"), new ProductSpecs.SpecLine("소재", "면 100%"), new ProductSpecs.SpecLine("어깨너비", "46cm"),
				new ProductSpecs.SpecLine("모델명", "DS-01"))));
		var written = new PageDraft("셔츠", List.of(section(SectionKind.CARE, "관리"), section(SectionKind.HOWTO, "사용법"),
				section(SectionKind.FIT, "핏"), section(SectionKind.FEATURE, "특징"), section(SectionKind.HERO, "대표"),
				section(SectionKind.INGREDIENTS, "성분")));
		UUID first = UUID.randomUUID(), second = UUID.randomUUID(), third = UUID.randomUUID();
		var draft = PageAssembly.arrange(PageKind.DETAIL, PageCategory.CLOTHING, written, product, true, List.of(first, second, third));
		// 업종 구성에 없는 구역(사용법·성분)은 빼고, 의류 순서로 놓는다
		assertThat(draft.sections()).extracting(Section::kind).containsExactly(SectionKind.HERO, SectionKind.FEATURE, SectionKind.FIT,
				SectionKind.SIZE, SectionKind.SPECS, SectionKind.CARE, SectionKind.PURCHASE);
		assertThat(draft.sections().get(3).blocks()).extracting(Block::text).containsExactly("총장|70cm", "어깨너비|46cm");
		assertThat(draft.sections().get(4).blocks()).extracting(Block::text).containsExactly("소재|면 100%", "모델명|DS-01");
		// 핏 구역도 사진을 받는다. 세탁·관리와 표는 받지 않는다
		assertThat(draft.sections()).extracting(Section::photoId).containsExactly(first, second, third, null, null, null, null);
	}

	@Test
	void cosmeticsCopiesIngredientFactAsIs() {
		var facts = List.of(new Fact("fact_01", "보습 24시간", "자체 시험"), new Fact("fact_02", "전성분 : 정제수, 글리세린, 1,2-헥산다이올", ""));
		var product = new PageAssembly.Product("수분 크림", "25,000원", null,
				new ProductSpecs(List.of(new ProductSpecs.SpecLine("용량", "50ml"), new ProductSpecs.SpecLine("전성분", "정제수 외"))), facts);
		var written = new PageDraft("크림", List.of(section(SectionKind.HOWTO, "사용법"), section(SectionKind.INGREDIENTS, "성분"),
				section(SectionKind.HERO, "대표"), section(SectionKind.FIT, "핏"), section(SectionKind.INGREDIENT_LIST, "AI가 쓴 전성분")));
		var draft = PageAssembly.arrange(PageKind.DETAIL, PageCategory.COSMETICS, written, product, false, List.of());
		assertThat(draft.sections()).extracting(Section::kind).containsExactly(SectionKind.HERO, SectionKind.INGREDIENTS, SectionKind.HOWTO,
				SectionKind.INGREDIENT_LIST, SectionKind.SPECS, SectionKind.PURCHASE);
		// 사실을 그대로 옮기고 그 번호를 단다. 상세 정보의 전성분 줄은 쓰지 않는다
		assertThat(draft.sections().get(3).blocks()).singleElement().satisfies(b -> {
			assertThat(b.text()).isEqualTo("정제수, 글리세린, 1,2-헥산다이올");
			assertThat(b.factIds()).containsExactly("fact_02");
		});
		assertThat(draft.sections().get(4).blocks()).extracting(Block::text).containsExactly("용량|50ml");

		// 전성분 사실이 없으면 상세 정보의 전성분 줄을, 그것도 없으면 구역을 만들지 않는다
		var fromSpecs = PageAssembly.arrange(PageKind.DETAIL, PageCategory.COSMETICS, written,
				new PageAssembly.Product("수분 크림", null, null, product.specs(), List.of(facts.getFirst())), false, List.of());
		assertThat(fromSpecs.sections().get(3).blocks()).extracting(Block::text).containsExactly("정제수 외");
		var none = PageAssembly.arrange(PageKind.DETAIL, PageCategory.COSMETICS, written,
				new PageAssembly.Product("수분 크림", null, null, null, facts.subList(0, 1)), false, List.of());
		assertThat(none.sections()).extracting(Section::kind).doesNotContain(SectionKind.INGREDIENT_LIST, SectionKind.SPECS);
	}

	@Test
	void categoryComesFromGenreAndAddsItsNotices() {
		assertThat(PageCategory.of(ProductLine.CLOTHING)).isEqualTo(PageCategory.CLOTHING);
		assertThat(PageCategory.of(ProductLine.COSMETICS)).isEqualTo(PageCategory.COSMETICS);
		assertThat(PageCategory.of(ProductLine.GENERAL)).isEqualTo(PageCategory.GENERAL);
		assertThat(PageCategory.of(null)).isEqualTo(PageCategory.GENERAL);
		// 화면은 서버가 보낸 업종 추천을 그대로 구성 이름으로 쓴다
		for (ProductLine line : ProductLine.values()) assertThat(PageCategory.of(line).name()).isEqualTo(line.name());
		var options = new PageOptions(true, null, null, null, List.of("브랜드 고지", "상처가 있는 부위 등에는 사용을 자제할 것"), null);
		var cosmetics = options.withCategory(PageCategory.COSMETICS);
		// 셀러 고지가 앞에, 업종 고지가 뒤에. 같은 문장은 한 번만
		assertThat(cosmetics.notices()).hasSize(4).startsWith("브랜드 고지", "상처가 있는 부위 등에는 사용을 자제할 것");
		assertThat(cosmetics.layout()).isEqualTo(PageCategory.COSMETICS);
		assertThat(options.withCategory(PageCategory.CLOTHING).notices()).containsExactly("브랜드 고지", "상처가 있는 부위 등에는 사용을 자제할 것");
		assertThat(options.layout()).isEqualTo(PageCategory.GENERAL);
		assertThat(cosmetics.withoutCategory().category()).isNull();
		// AI가 업종 구성에 없는 구역을 쓰면 특징 구역으로 본다
		assertThat(SectionKind.read("SIZE", PageKind.DETAIL, PageCategory.CLOTHING)).isEqualTo(SectionKind.SIZE);
		assertThat(SectionKind.read("CARE", PageKind.DETAIL, PageCategory.COSMETICS)).isEqualTo(SectionKind.FEATURE);
		assertThat(SectionKind.read("FIT", PageKind.DETAIL)).isEqualTo(SectionKind.FEATURE);
	}

	@Test
	void unknownNamesFromAiFallBackToMiddleSection() {
		assertThat(SectionKind.read("hero", PageKind.DETAIL)).isEqualTo(SectionKind.HERO);
		assertThat(SectionKind.read("INTRO", PageKind.DETAIL)).isEqualTo(SectionKind.FEATURE);
		assertThat(SectionKind.read(null, PageKind.BLOG)).isEqualTo(SectionKind.BODY);
		assertThat(BlockType.read("bullet")).isEqualTo(BlockType.BULLET);
		assertThat(BlockType.read("SPEC_ROW")).isEqualTo(BlockType.TEXT);
		// 안내(필수 고지)는 코드만 붙인다. AI가 쓴 안내는 고칠 수 있는 문단이 된다
		assertThat(BlockType.read("NOTICE")).isEqualTo(BlockType.TEXT);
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

	@Test
	void noticesGoToTheLastSectionAsNoticeBlocks() {
		var notices = List.of("부가세 별도", "개인차가 있을 수 있어요");
		// 블로그: 마무리 구역의 끝. 마무리 구역이 없으면 만든다
		var blog = new PageDraft("제목", List.of(new Section(SectionKind.INTRO, null, null, List.of(Block.text("도입"))),
				new Section(SectionKind.CLOSING, null, null, List.of(Block.text("마무리")))));
		var withNotices = PageAssembly.withNotices(PageKind.BLOG, blog, notices);
		assertThat(withNotices.sections()).hasSize(2);
		assertThat(withNotices.sections().get(1).blocks()).extracting(Block::type, Block::text).containsExactly(
				tuple(BlockType.TEXT, "마무리"), tuple(BlockType.NOTICE, "부가세 별도"),
				tuple(BlockType.NOTICE, "개인차가 있을 수 있어요"));
		var noClosing = PageAssembly.withNotices(PageKind.BLOG, new PageDraft("제목", blog.sections().subList(0, 1)), notices);
		assertThat(noClosing.sections().getLast().kind()).isEqualTo(SectionKind.CLOSING);
		assertThat(noClosing.sections().getLast().blocks()).allSatisfy(b -> assertThat(b.type()).isEqualTo(BlockType.NOTICE));

		// 상세페이지: 구매 안내 구역의 맨 앞 (제품·가격 표 위)
		var detail = new PageDraft("제목", List.of(new Section(SectionKind.HERO, null, null, List.of(Block.text("대표"))),
				new Section(SectionKind.PURCHASE, "구매 안내", null, List.of(BlockType.row("제품", "텀블러")))));
		var purchase = PageAssembly.withNotices(PageKind.DETAIL, detail, notices).sections().get(1).blocks();
		assertThat(purchase).extracting(Block::type).containsExactly(BlockType.NOTICE, BlockType.NOTICE, BlockType.SPEC_ROW);

		// 다시 불러도 두 번 붙지 않고, 고지가 없으면 그대로다
		assertThat(PageAssembly.withNotices(PageKind.BLOG, withNotices, notices)).isEqualTo(withNotices);
		assertThat(PageAssembly.withNotices(PageKind.BLOG, blog, List.of())).isSameAs(blog);
	}

	@Test
	void blogGetsOnePriceLineOnlyWhenAskedAndMissing() {
		var notice = BlockType.noticeOf("협찬을 받아 쓴 글입니다");
		var blog = new PageDraft("제목", List.of(new Section(SectionKind.BODY, null, null, List.of(Block.text("본문"))),
				new Section(SectionKind.CLOSING, null, null, List.of(Block.text("마무리"), notice))));
		// 가격이 없으면 마무리 끝, 고지 앞에 한 줄
		var priced = PageAssembly.withPrice(PageKind.BLOG, blog, "39,000원", true);
		assertThat(priced.sections().get(1).blocks()).extracting(Block::text).containsExactly("마무리", "가격: 39,000원", "협찬을 받아 쓴 글입니다");
		// 표기가 달라도 같은 값이 이미 있으면 그대로
		var written = blog.withBlock(1, 0, Block.text("지금 3만 9천 원에 만날 수 있어요"));
		assertThat(PageAssembly.withPrice(PageKind.BLOG, written, "39,000원", true)).isEqualTo(written);
		// 가격 넣기를 안 골랐거나 상세페이지면 그대로
		assertThat(PageAssembly.withPrice(PageKind.BLOG, blog, "39,000원", false)).isEqualTo(blog);
		assertThat(PageAssembly.withPrice(PageKind.DETAIL, blog, "39,000원", true)).isEqualTo(blog);
		// 마무리 구역이 없으면 만든다
		var noClosing = new PageDraft("제목", blog.sections().subList(0, 1));
		assertThat(PageAssembly.withPrice(PageKind.BLOG, noClosing, "39,000원", true).sections()).extracting(Section::kind)
				.containsExactly(SectionKind.BODY, SectionKind.CLOSING);
	}

	@Test
	void foodCopiesAllMatchingFactsWithIdsAndLeavesOnlyOtherSpecs() {
		var facts = List.of(new Fact("f1", "원재료: 귀리,  사과", null), new Fact("f2", "영양성분 1봉당 120kcal", null),
				new Fact("f3", "영양정보：단백질 3g", null), new Fact("f4", "엄선한 원재료", null));
		var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("원재료", "귀리 외"),
				new ProductSpecs.SpecLine("영양정보", "라벨 참조"), new ProductSpecs.SpecLine("내용량", "30g")));
		var product = new PageAssembly.Product("귀리바", null, null, specs, facts);
		var written = new PageDraft("귀리바", List.of(section(SectionKind.HOWTO, "먹는 법"), section(SectionKind.FEATURE, "특징"),
				section(SectionKind.RAW_MATERIALS, "AI 원재료"), section(SectionKind.NUTRITION, "AI 영양정보"),
				section(SectionKind.HERO, "대표"), section(SectionKind.INGREDIENTS, "화장품")));
		var draft = PageAssembly.arrange(PageKind.DETAIL, PageCategory.FOOD, written, product, false, List.of());
		assertThat(draft.sections()).extracting(Section::kind).containsExactly(SectionKind.HERO, SectionKind.FEATURE,
				SectionKind.RAW_MATERIALS, SectionKind.NUTRITION, SectionKind.HOWTO, SectionKind.SPECS, SectionKind.PURCHASE);
		assertThat(draft.sections().get(2).blocks()).containsExactly(Block.text("원재료: 귀리,  사과", List.of("f1")));
		assertThat(draft.sections().get(3).blocks()).containsExactly(Block.text("영양성분 1봉당 120kcal", List.of("f2")),
				Block.text("영양정보：단백질 3g", List.of("f3")));
		assertThat(draft.sections().get(5).blocks()).extracting(Block::text).containsExactly("내용량|30g");
		assertThat(draft.filledByCode(2)).isTrue();
		assertThat(draft.filledByCode(3)).isTrue();
		assertThat(PageCategory.FOOD.sectionLabel(SectionKind.HOWTO)).isEqualTo("먹는 법·보관");
		assertThat(PageCategory.GENERAL.sectionLabel(SectionKind.HOWTO)).isEqualTo("사용법");
	}

	@Test
	void foodFallsBackToEachSpecIndependentlyAndOmitsMissingSections() {
		var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("원재료", "보리"), new ProductSpecs.SpecLine("영양성분", "열량 5kcal")));
		var fromSpecs = PageAssembly.arrange(PageKind.DETAIL, PageCategory.FOOD, PageDraft.EMPTY,
				new PageAssembly.Product("보리차", null, null, specs), false, List.of());
		assertThat(fromSpecs.sections()).extracting(Section::kind).containsExactly(SectionKind.RAW_MATERIALS, SectionKind.NUTRITION, SectionKind.PURCHASE);
		assertThat(fromSpecs.sections().get(0).blocks()).containsExactly(Block.text("보리"));
		assertThat(fromSpecs.sections().get(1).blocks()).containsExactly(Block.text("열량 5kcal"));
		var absent = PageAssembly.arrange(PageKind.DETAIL, PageCategory.FOOD, fromSpecs,
				new PageAssembly.Product("보리차", null, null, null), false, List.of());
		assertThat(absent.sections()).extracting(Section::kind).containsExactly(SectionKind.PURCHASE);
		var general = PageAssembly.arrange(PageKind.DETAIL, PageCategory.GENERAL, PageDraft.EMPTY,
				new PageAssembly.Product("보리차", null, null, specs), false, List.of());
		assertThat(general.sections().getFirst().blocks()).extracting(Block::text).containsExactly("원재료|보리", "영양성분|열량 5kcal");
	}
}
