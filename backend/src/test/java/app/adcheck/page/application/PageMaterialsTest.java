package app.adcheck.page.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheet.RetiredFact;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.FactLock;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageAssembly;
import app.adcheck.page.domain.PageCategory;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.Rule;
import app.adcheck.page.domain.Section;
import app.adcheck.page.domain.SectionKind;
import app.adcheck.shared.domain.ProductLine;
import app.adcheck.shared.domain.ProductSpecs;

/** 전성분 구역: 만드는 쪽과 검사하는 쪽이 같은 목록을 쓰고, 지금 사실과 다르면 검수에서 걸린다. */
class PageMaterialsTest {

	private static final UUID BRAND = UUID.randomUUID();
	private static final UUID PRODUCT = UUID.randomUUID();
	private static final PageOptions COSMETICS = PageOptions.defaults().withCategory(PageCategory.COSMETICS);

	private static ProductSheet.Fact fact(String code, String content) {
		return new ProductSheet.Fact(UUID.randomUUID(), code, content, "제품 라벨");
	}

	private static ProductSheet sheet(ProductSpecs specs, ProductSheet.Fact... facts) {
		var brand = new ProductSheet.Brand(BRAND, "모닝데이", new ProductSheet.Tone(true, false, "차분함"), List.of(), "#222222");
		var product = new ProductSheet.Product(PRODUCT, BRAND, "수분 크림", "25000", "25,000원", null, null, specs, null);
		return new ProductSheet(brand, product, List.of(facts), List.of());
	}

	/** 사실로 만든 상세페이지 초안 (만드는 쪽과 같은 코드) */
	private static PageDraft made(PageMaterials materials) {
		var written = new PageDraft("수분 크림", List.of(new Section(SectionKind.HERO, null, null, List.of(Block.text("아침에 바르기 좋아요.")))));
		var draft = PageAssembly.arrange(PageKind.DETAIL, PageCategory.COSMETICS, written, materials.product(), false, List.of());
		return PageAssembly.withNotices(PageKind.DETAIL, draft, COSMETICS.notices());
	}

	private static int ingredientAt(PageDraft draft) {
		for (int i = 0; i < draft.sections().size(); i++) if (draft.sections().get(i).kind() == SectionKind.INGREDIENT_LIST) return i;
		return -1;
	}

	private static PageDraft withIngredients(PageDraft draft, String... texts) {
		int at = ingredientAt(draft);
		var blocks = new ArrayList<Block>();
		for (String text : texts) blocks.add(Block.text(text, List.of("fact_01")));
		return draft.withSection(at, draft.sections().get(at).withBlocks(blocks));
	}

	@Test
	void madeIngredientListPassesAndChangedListFails() {
		var materials = PageMaterials.of(sheet(null, fact("fact_01", "전성분: 정제수, 글리세린")), COSMETICS);
		PageDraft draft = made(materials);
		assertThat(draft.sections().get(ingredientAt(draft)).blocks()).extracting(Block::text).containsExactly("정제수, 글리세린");
		assertThat(materials.check(draft, Page.KOREAN).passed()).isTrue();

		// 사람이 고쳤거나 예전 사실로 만든 목록은 지금 사실과 다르면 걸린다. 바꿀 값으로 지금 목록을 준다
		var changed = materials.check(withIngredients(draft, "정제수, 향료"), Page.KOREAN);
		assertThat(changed.passed()).isFalse();
		assertThat(changed.failures()).singleElement().satisfies(f -> {
			assertThat(f.sectionIndex()).isEqualTo(ingredientAt(draft));
			assertThat(f.blockIndex()).isZero();
			assertThat(f.found()).isEqualTo("정제수, 향료");
			assertThat(f.suggest()).isEqualTo("정제수, 글리세린");
		});
	}

	@Test
	void replacedIngredientFactCatchesOldListEvenWithOldCode() {
		var old = fact("fact_01", "전성분: 정제수, 향료");
		var now = fact("fact_05", "전성분: 정제수, 글리세린");
		var before = made(PageMaterials.of(sheet(null, old), COSMETICS));
		assertThat(before.sections().get(ingredientAt(before)).blocks().getFirst().text()).isEqualTo("정제수, 향료");

		// 전성분 사실을 새 값으로 바꾼 뒤: 예전 번호(fact_01)를 단 예전 목록은 걸리고, 목록만 지금 값으로 고치면 통과한다
		var materials = PageMaterials.of(sheet(null, now), COSMETICS, List.of(new RetiredFact(old, now)));
		var report = materials.check(before, Page.KOREAN);
		assertThat(report.passed()).isFalse();
		assertThat(report.failures()).extracting(Finding::rule).contains(Rule.RETIRED_VALUE);
		assertThat(materials.check(withIngredients(before, "정제수, 글리세린"), Page.KOREAN).passed()).isTrue();
	}

	@Test
	void removedIngredientFactFails() {
		var before = made(PageMaterials.of(sheet(null, fact("fact_01", "전성분: 정제수, 글리세린")), COSMETICS));
		var materials = PageMaterials.of(sheet(null, fact("fact_02", "보습 24시간")), COSMETICS);
		var report = materials.check(before, Page.KOREAN);
		assertThat(report.passed()).isFalse();
		assertThat(report.failures()).anySatisfy(f -> assertThat(f.sectionIndex()).isEqualTo(ingredientAt(before)));
	}

	@Test
	void specLineIsUsedWhenNoIngredientFactAndNonListFactIsNotAnIngredientList() {
		var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("전성분", "정제수, 글리세린")));
		// "전성분 검사 완료"는 목록이 아니므로 전성분으로 옮기지 않는다
		var materials = PageMaterials.of(sheet(specs, fact("fact_01", "전성분 검사 완료")), COSMETICS);
		PageDraft draft = made(materials);
		assertThat(draft.sections().get(ingredientAt(draft)).blocks()).extracting(Block::text).containsExactly("정제수, 글리세린");
		assertThat(materials.check(draft, Page.KOREAN).passed()).isTrue();
		assertThat(materials.check(withIngredients(draft, "정제수"), Page.KOREAN).passed()).isFalse();
		// 구분자 없이 쉼표로 나뉜 목록은 전성분으로 본다
		var listed = PageMaterials.of(sheet(specs, fact("fact_01", "전성분 정제수, 부틸렌글라이콜")), COSMETICS);
		assertThat(made(listed).sections().get(ingredientAt(made(listed))).blocks()).extracting(Block::text)
				.containsExactly("정제수, 부틸렌글라이콜");
	}

	@Test
	void onlyPickedFactsAreUsedForTheIngredientList() {
		var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("전성분", "정제수 외")));
		var picked = new PageOptions(false, null, null, List.of("fact_02"), null, PageCategory.COSMETICS);
		var materials = PageMaterials.of(sheet(specs, fact("fact_01", "전성분: 정제수, 글리세린"), fact("fact_02", "보습 24시간")), picked);
		PageDraft draft = made(materials);
		assertThat(draft.sections().get(ingredientAt(draft)).blocks()).extracting(Block::text).containsExactly("정제수 외");
		assertThat(materials.check(draft, Page.KOREAN).passed()).isTrue();
	}

	@Test
	void singleIngredientCountsButNonIngredientWordsDoNot() {
		// 구분자도 쉼표도 없는 한 가지 성분도 전성분이다 (예전 글과 같은 판별)
		var single = PageMaterials.of(sheet(null, fact("fact_01", "전성분 정제수")), COSMETICS);
		PageDraft draft = made(single);
		assertThat(draft.sections().get(ingredientAt(draft)).blocks()).extracting(Block::text).containsExactly("정제수");
		assertThat(single.check(draft, Page.KOREAN).passed()).isTrue();

		// 쉼표가 있어도 성분이 아닌 말(검사·확인 등)이 들어 있으면 목록이 아니다. 상세 정보의 전성분 줄을 쓴다
		var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("전성분", "정제수, 글리세린")));
		var notList = PageMaterials.of(sheet(specs, fact("fact_01", "전성분 검사 완료, 저자극 확인")), COSMETICS);
		PageDraft fromSpecs = made(notList);
		assertThat(fromSpecs.sections().get(ingredientAt(fromSpecs)).blocks()).extracting(Block::text).containsExactly("정제수, 글리세린");
		assertThat(notList.check(fromSpecs, Page.KOREAN).passed()).isTrue();
		// 구분자가 있으면 목록이다
		var separated = PageMaterials.of(sheet(null, fact("fact_01", "전성분: 정제수, 확인된 추출물")), COSMETICS);
		assertThat(made(separated).sections().get(ingredientAt(made(separated))).blocks()).extracting(Block::text)
				.containsExactly("정제수, 확인된 추출물");
	}

	@Test
	void specLineAboutIngredientCheckStaysInSpecs() {
		var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("전성분 검사", "완료"), new ProductSpecs.SpecLine("용량", "50ml")));
		var materials = PageMaterials.of(sheet(specs, fact("fact_02", "보습 24시간")), COSMETICS);
		PageDraft draft = made(materials);
		assertThat(ingredientAt(draft)).isEqualTo(-1);
		var specsSection = draft.sections().stream().filter(sec -> sec.kind() == SectionKind.SPECS).findFirst().orElseThrow();
		assertThat(specsSection.blocks()).extracting(Block::text).containsExactly("전성분 검사|완료", "용량|50ml");
		assertThat(materials.check(draft, Page.KOREAN).passed()).isTrue();
	}

	@Test
	void foodRechecksSelectedFactsAndSpecFallbackAndRequiresNoticeOnce() {
		var specs = new ProductSpecs(List.of(new ProductSpecs.SpecLine("영양정보", "단백질 3g")));
		var old = fact("f1", "원재료: 우유");
		var now = fact("f3", "원재료: 콩");
		var options = new PageOptions(false, null, null, List.of("f1"), List.of("판매자 고지"), null)
				.withCategory(PageCategory.FOOD).withCategory(PageCategory.FOOD);
		assertThat(options.notices()).containsExactly("판매자 고지", "소비기한·보관 방법은 제품 표시를 확인해 주세요.");
		var materials = PageMaterials.of(sheet(specs, now, fact("f2", "영양성분: 단백질 5g")), options, List.of(new RetiredFact(old, now)));
		var draft = PageAssembly.arrange(PageKind.DETAIL, options.layout(), new PageDraft("두유", List.of()), materials.product(), false, List.of());
		assertThat(draft.sections().get(0).blocks()).containsExactly(Block.text("원재료: 콩", List.of("f3")));
		assertThat(draft.sections().get(1).blocks()).containsExactly(Block.text("단백질 3g"));
		assertThat(materials.check(draft, Page.KOREAN).failures()).extracting(Finding::rule).containsOnly(Rule.MISSING_NOTICE);
		var complete = PageAssembly.withNotices(PageKind.DETAIL, draft, options.notices());
		assertThat(complete.sections().getLast().hasNotice()).isTrue();
		assertThat(materials.check(complete, Page.KOREAN).passed()).isTrue();
		var changed = complete.withBlock(0, 0, Block.text("원재료: 쌀")).withBlock(1, 0, Block.text("지방 3g"));
		assertThat(materials.check(changed, Page.KOREAN).failures()).filteredOn(f -> f.rule() == Rule.RETIRED_VALUE)
				.extracting(Finding::suggest).containsExactly("원재료: 콩", "단백질 3g");
		var removed = PageMaterials.of(sheet(null), options);
		assertThat(removed.check(complete, Page.KOREAN).failures()).filteredOn(f -> f.rule() == Rule.RETIRED_VALUE)
				.extracting(Finding::sectionIndex).containsExactly(0, 1);
	}

	@Test
	void foodClaimsFailOnHeadingsAndCodeFilledBlocksAndStayForCorrection() {
		var options = PageOptions.defaults().withCategory(PageCategory.FOOD);
		var materials = PageMaterials.of(sheet(null, fact("f1", "원재료: 살 빠지는 귀리"), fact("f2", "영양정보: 혈당 개선")), options);
		var written = new PageDraft("면역력 강화", List.of(new Section(SectionKind.FEATURE, "다이어트 효과", null, List.of(Block.text("감기 치료")))));
		var draft = PageAssembly.arrange(PageKind.DETAIL, options.layout(), written, materials.product(), false, List.of());
		var report = materials.check(PageAssembly.withNotices(PageKind.DETAIL, draft, options.notices()), Page.KOREAN);
		assertThat(report.failures()).extracting(Finding::found).containsExactly("면역력", "다이어트 효과", "치료", "살 빠지는", "혈당");
		assertThat(FactLock.dropFailed(draft, report, "귀리").draft().sections()).extracting(Section::kind)
				.contains(SectionKind.RAW_MATERIALS, SectionKind.NUTRITION);
	}

	@Test
	void foodProductAlsoChecksBlogWithoutAddingDetailLayout() {
		var ctx = sheet(null);
		var food = new ProductSheet.Product(PRODUCT, BRAND, "보리차", null, null, null, null, null, ProductLine.FOOD);
		var draft = new PageDraft("보리차", List.of(new Section(SectionKind.BODY, null, null, List.of(Block.text("다이어트 효과")))));
		assertThat(PageMaterials.of(ctx, PageOptions.defaults()).check(draft, Page.KOREAN).passed()).isTrue();
		var materials = PageMaterials.of(new ProductSheet(ctx.brand(), food, List.of(), List.of()), PageOptions.defaults());
		assertThat(materials.check(draft, Page.KOREAN).failures()).extracting(Finding::found).containsExactly("다이어트 효과");
	}
}
