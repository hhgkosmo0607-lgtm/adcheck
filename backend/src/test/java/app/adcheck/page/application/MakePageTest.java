package app.adcheck.page.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import app.adcheck.catalog.application.api.ProductSheet;
import app.adcheck.catalog.application.api.ProductSheets;
import app.adcheck.page.application.port.PageFiles;
import app.adcheck.page.application.port.PagePainter;
import app.adcheck.page.application.port.PageStore;
import app.adcheck.page.application.port.PageWriterAi;
import app.adcheck.page.domain.Block;
import app.adcheck.page.domain.BlockType;
import app.adcheck.page.domain.Dropped;
import app.adcheck.page.domain.Finding;
import app.adcheck.page.domain.Page;
import app.adcheck.page.domain.PageCategory;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.page.domain.PageReport;
import app.adcheck.page.domain.PageStage;
import app.adcheck.page.domain.Rule;
import app.adcheck.page.domain.Section;
import app.adcheck.page.domain.SectionKind;
import app.adcheck.shared.application.port.AiUsageStore;
import app.adcheck.shared.domain.JobStatus;
import app.adcheck.shared.domain.RetryableFailure;
import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.AiUsageEntry;
import app.adcheck.shared.domain.ai.AiUsageEntry.Outcome;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.shared.domain.ai.UsageCarrying;
import app.adcheck.support.Samples;

/** 제작 흐름을 가짜 포트로 본다: 잠금 → 걸린 블록 한 번 다시 쓰기 → 그래도 걸리면 빼기 → 의미 검수 → 그리기. */
class MakePageTest {

	private static final UserId USER = new UserId(UUID.randomUUID());
	private static final LlmUsage USAGE = new LlmUsage(Stage.COPY, "test", 1, 1, BigDecimal.ZERO, 1);

	/** 메모리 저장소 */
	static class MemoryStore implements PageStore {
		final Map<UUID, Page> pages = new HashMap<>();

		public void insert(UserId user, Page page) { pages.put(page.id(), page); }
		public Optional<Page> find(UserId user, UUID id) { return Optional.ofNullable(pages.get(id)); }
		public List<Page> list(UserId user, UUID productId) { return List.copyOf(pages.values()); }
		RuntimeException saveError;
		public boolean save(UserId user, Page page) {
			if (saveError != null && page.done()) throw saveError; // 마지막 저장에서 회수를 알아챈다
			return pages.computeIfPresent(page.id(), (id, old) -> page) != null;
		}
		public void saveReportIfUnchanged(UserId user, Page checked, PageReport report) {
			pages.replace(checked.id(), checked, checked.edited(checked.draft(), report, checked.images()));
		}
		public boolean delete(UserId user, UUID id) { return pages.remove(id) != null; }
	}

	/** 정해 둔 글·고친 글·지적을 돌려주는 가짜 AI */
	static class FakeAi implements PageWriterAi {
		PageDraft written;
		List<Fix> fixes = List.of();
		List<Remark> remarks = List.of();
		RuntimeException reviewFailure;
		RuntimeException writeFailure;
		final List<List<Finding>> repairCalls = new ArrayList<>();

		public Written write(PageKind kind, ProductSheet context, PageOptions options) {
			if (writeFailure != null) throw writeFailure;
			return new Written(written, List.of(USAGE));
		}

		public Repaired repair(ProductSheet context, PageDraft draft, List<Finding> failed) {
			repairCalls.add(failed);
			return new Repaired(fixes, List.of(USAGE));
		}

		public Reviewed review(ProductSheet context, PageDraft draft) {
			if (reviewFailure != null) throw reviewFailure;
			return new Reviewed(remarks, List.of(USAGE));
		}
	}

	static class Busy extends RuntimeException implements RetryableFailure {
		public boolean temporary() { return true; }
		public String failureMessage() { return "AI가 붐빕니다"; }
	}

	/** 실패한 시도의 사용량 줄을 지닌 실패 (LlmException처럼) */
	static class BilledFailure extends Busy implements UsageCarrying {
		final List<LlmUsage> rows;
		BilledFailure(List<LlmUsage> rows) { this.rows = rows; }
		public List<LlmUsage> usages() { return rows; }
	}

	static final LlmUsage FAILED_ROW = new LlmUsage(Stage.COPY, "failed:first", 0, 0, new BigDecimal("0.02"), 1);

	/** 기록한 사용량 묶음 */
	static class Usages implements AiUsageStore {
		final List<Outcome> outcomes = new ArrayList<>();
		final List<Integer> calls = new ArrayList<>();

		public void record(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome) {
			outcomes.add(outcome);
			calls.add(usages.size());
		}
		public void recordEdit(UserId user, UUID requestId, UUID contentId, UUID productId, List<LlmUsage> usages, Outcome outcome) { }
		public List<AiUsageEntry> list(UserId user, java.time.Instant from, java.time.Instant to) { return List.of(); }
	}

	private final MemoryStore store = new MemoryStore();
	private final FakeAi ai = new FakeAi();
	private final Usages usages = new Usages();
	private final List<PagePainter.Sheet> painted = new ArrayList<>();
	private final List<PageStage> stages = new ArrayList<>();
	private MakePage make;
	private final List<String> deleted = new ArrayList<>();

	@BeforeEach
	void setUp() {
		ProductSheets catalog = mock(ProductSheets.class);
		when(catalog.sheet(any(), any())).thenReturn(Samples.sheet());
		PageFiles files = new PageFiles() {
			public List<String> write(UserId user, UUID pageId, List<byte[]> jpegs) {
				String folder = PageFiles.folder(user, pageId) + UUID.randomUUID() + "/";
				return java.util.stream.IntStream.range(0, jpegs.size()).mapToObj(i -> folder + i + ".jpg").toList();
			}
			public void delete(List<String> paths) { deleted.addAll(paths); }
			public byte[] photo(String storagePath) { return new byte[0]; }
		};
		PagePainter painter = sheet -> {
			painted.add(sheet);
			return List.of(new byte[] { 1 }, new byte[] { 2 });
		};
		make = new MakePage(store, catalog, ai, new PageImages(painter, files), usages, new BlogPhotos(query -> List.of()));
	}

	/**
	 * 회수당해 저장하지 못한 시도(JobLeaseLost)는 자기가 그린 이미지만 지우고 지금 글의 이미지는 남긴다.
	 * 전에는 그리기 전에 글 폴더를 통째로 비워, 늦게 깨어난 서버가 다른 서버가 만든 이미지를 지우고 덮어썼다
	 */
	@Test
	void lostLeaseDeletesOnlyItsOwnImages() {
		ai.written = new PageDraft("온기로 텀블러", List.of(
				new Section(SectionKind.HERO, null, null, List.of(text("하루를 따뜻하게"))),
				new Section(SectionKind.FEATURE, "가벼운 280g", null, List.of(text("가방에 넣어도 가벼워요.", "fact_02")))));
		Page page = request(PageKind.DETAIL);
		List<String> current = List.of("current/1.jpg", "current/2.jpg");
		store.pages.put(page.id(), page.edited(page.draft(), page.report(), current));
		store.saveError = new app.adcheck.shared.domain.JobLeaseLost(new app.adcheck.shared.domain.JobLease(UUID.randomUUID(), UUID.randomUUID()));
		assertThatThrownBy(() -> make.make(USER, page.id(), stages::add)).isInstanceOf(app.adcheck.shared.domain.JobLeaseLost.class);
		assertThat(deleted).hasSize(2).doesNotContainAnyElementsOf(current);
		assertThat(store.pages.get(page.id()).images()).isEqualTo(current);
	}

	/** 저장하면 예전 이미지를 지운다 (고친 뒤 장수가 줄어도 예전 뒷장이 남지 않는다) */
	@Test
	void savedPageDeletesTheOldImages() {
		ai.written = new PageDraft("온기로 텀블러", List.of(
				new Section(SectionKind.HERO, null, null, List.of(text("하루를 따뜻하게"))),
				new Section(SectionKind.FEATURE, "가벼운 280g", null, List.of(text("가방에 넣어도 가벼워요.", "fact_02")))));
		Page page = request(PageKind.DETAIL);
		List<String> old = List.of("old/1.jpg", "old/2.jpg", "old/3.jpg");
		store.pages.put(page.id(), page.edited(page.draft(), page.report(), old));
		Page done = make.make(USER, page.id(), stages::add);
		assertThat(deleted).containsExactlyInAnyOrderElementsOf(old);
		assertThat(done.images()).doesNotContainAnyElementsOf(old).hasSize(2);
	}

	private Page request(PageKind kind) {
		Page page = Page.requested(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, kind, PageOptions.defaults());
		store.insert(USER, page);
		return page;
	}

	private static Block text(String text, String... ids) {
		return new Block(BlockType.TEXT, text, List.of(ids));
	}

	private static Section body(Block... blocks) {
		return new Section(SectionKind.BODY, "본문", null, List.of(blocks));
	}

	@Test
	void unbackedBlocksAreDroppedAndMemoIsRewrittenOnce() {
		ai.written = new PageDraft("온기로 텀블러 이야기", List.of(body(
				text("아침에 담은 커피가 12시간 뒤에도 따뜻해요.", "fact_01"),
				text("보온이 48시간 이어져요.", "fact_01"),
				text("사진 추가 예정"),
				text("스타벅스 컵만큼 익숙해요."))));
		// 작업 메모 블록은 고쳐 오고, 금지 표현 블록은 고쳐도 또 걸린다
		ai.fixes = List.of(new PageWriterAi.Fix(0, 1, text("가방에 쏙 들어가요.")), new PageWriterAi.Fix(0, 2, text("스타벅스처럼 써요.")));
		ai.remarks = List.of(new PageWriterAi.Remark("가방에 쏙 들어가요.", "크기를 말한 사실이 없습니다"), new PageWriterAi.Remark("글에 없는 문장", "버려질 지적"));
		Page page = request(PageKind.BLOG);

		Page done = make.make(USER, page.id(), stages::add);

		assertThat(done.status()).isEqualTo(JobStatus.DONE);
		assertThat(done.draft().sections().getFirst().blocks()).extracting(Block::text)
				.containsExactly("아침에 담은 커피가 12시간 뒤에도 따뜻해요.", "가방에 쏙 들어가요.");
		// 사실 잠금이 뺀 것과, 다시 써도 걸려서 뺀 것이 이유와 함께 남는다
		assertThat(done.dropped()).extracting(Dropped::text).containsExactly("보온이 48시간 이어져요.", "스타벅스처럼 써요.");
		assertThat(done.dropped().getFirst().reason()).contains("근거 사실에 없는 숫자");
		assertThat(done.dropped().getLast().reason()).contains("브랜드에서 쓰지 않기로 한 표현");
		// 다시 쓰기는 걸린 블록만, 한 번만
		assertThat(ai.repairCalls).hasSize(1);
		assertThat(ai.repairCalls.getFirst()).extracting(Finding::rule).containsExactly(Rule.LEFTOVER, Rule.FORBIDDEN);
		// 글에 있는 문장을 인용한 지적만 CHECK로 붙고, 내보내기는 막지 않는다
		assertThat(done.report().passed()).isTrue();
		assertThat(done.report().findings()).singleElement().satisfies(f -> {
			assertThat(f.rule()).isEqualTo(Rule.MEANING);
			assertThat(f.blockIndex()).isEqualTo(1);
		});
		assertThat(done.images()).isEmpty();
		assertThat(painted).isEmpty();
		assertThat(stages).containsExactly(PageStage.WRITE, PageStage.LOCK, PageStage.REVIEW);
		assertThat(usages.outcomes).containsExactly(Outcome.SUCCEEDED);
		assertThat(usages.calls).containsExactly(3);
		assertThat(store.pages.get(page.id())).isEqualTo(done);
	}

	@Test
	void detailPageIsPaintedWithCodeFilledSections() {
		ai.written = new PageDraft("온기로 텀블러", List.of(
				new Section(SectionKind.HERO, null, null, List.of(text("하루를 따뜻하게"))),
				new Section(SectionKind.FEATURE, "가벼운 280g", null, List.of(text("가방에 넣어도 가벼워요.", "fact_02"))),
				new Section(SectionKind.PURCHASE, "AI가 쓴 구매 안내", null, List.of(text("단돈 100원")))));
		Page done = make.make(USER, request(PageKind.DETAIL).id(), stages::add);

		assertThat(done.draft().sections()).extracting(Section::kind).containsExactly(SectionKind.HERO, SectionKind.FEATURE, SectionKind.PURCHASE);
		assertThat(done.draft().sections().getLast().blocks()).extracting(Block::text)
				.containsExactly("제품|온기로 데일리 텀블러 480ml", "가격|29,000원", "구매처|https://example.com/shop");
		assertThat(done.dropped()).isEmpty();
		assertThat(done.report().passed()).isTrue();
		assertThat(done.images()).hasSize(2);
		assertThat(painted).singleElement().satisfies(sheet -> {
			assertThat(sheet.brand()).isEqualTo("온기로");
			assertThat(sheet.color()).isEqualTo("#E8A87C");
		});
		assertThat(ai.repairCalls).isEmpty();
		assertThat(stages).containsExactly(PageStage.WRITE, PageStage.LOCK, PageStage.REVIEW, PageStage.RENDER);
	}

	@Test
	void everythingDroppedStillFinishesButCannotBeExported() {
		ai.written = new PageDraft("세상에서 유일한 텀블러", List.of(body(text("판매 1위예요."))));
		Page done = make.make(USER, request(PageKind.BLOG).id(), stages::add);
		assertThat(done.draft().title()).isEqualTo("온기로 데일리 텀블러 480ml");
		assertThat(done.draft().sections()).isEmpty();
		assertThat(done.report().failures()).extracting(Finding::rule).containsExactly(Rule.EMPTY);
		assertThat(done.exportable()).isFalse();
		assertThat(done.dropped()).hasSize(2);
	}

	@Test
	void failedMeaningReviewIsShownAsCheckAndWriteFailureIsRecorded() {
		ai.written = new PageDraft("온기로 텀블러", List.of(body(text("출근길에 챙겨 보세요."))));
		ai.reviewFailure = new Busy();
		Page done = make.make(USER, request(PageKind.BLOG).id(), stages::add);
		assertThat(done.report().passed()).isTrue();
		assertThat(done.report().findings()).singleElement().satisfies(f -> assertThat(f.message()).contains("AI 의미 검수를 하지 못했습니다"));

		// 쓰기가 실패하면 그대로 던져 작업 대기열이 재시도·실패 처리를 하게 한다
		Page second = request(PageKind.BLOG);
		ai.written = null;
		assertThatThrownBy(() -> make.make(USER, second.id(), stages::add)).isInstanceOf(NullPointerException.class);
		assertThat(usages.outcomes).containsExactly(Outcome.SUCCEEDED, Outcome.FAILED);
		make.failed(USER, second.id(), "제작 중 오류가 났습니다");
		assertThat(store.pages.get(second.id()).status()).isEqualTo(JobStatus.FAILED);
		assertThat(store.pages.get(second.id()).error()).isEqualTo("제작 중 오류가 났습니다");
		// 그 사이 지워진 글은 조용히 넘어간다
		assertThat(make.make(USER, UUID.randomUUID(), stages::add)).isNull();
	}
	@Test
	void failedAttemptsAreRecordedWhenWritingFailsAndWhenReviewIsSkipped() {
		ai.writeFailure = new BilledFailure(List.of(FAILED_ROW, FAILED_ROW));
		assertThatThrownBy(() -> make.make(USER, request(PageKind.BLOG).id(), stages::add)).isInstanceOf(BilledFailure.class);
		assertThat(usages.outcomes).containsExactly(Outcome.FAILED);
		assertThat(usages.calls).containsExactly(2);

		ai.writeFailure = null;
		ai.written = new PageDraft("온기로 텀블러", List.of(body(text("출근길에 챙겨 보세요."))));
		ai.reviewFailure = new BilledFailure(List.of(FAILED_ROW));
		make.make(USER, request(PageKind.BLOG).id(), stages::add);
		// 쓰기 한 줄 + 건너뛴 검수의 실패한 시도 한 줄
		assertThat(usages.outcomes).containsExactly(Outcome.FAILED, Outcome.SUCCEEDED);
		assertThat(usages.calls).containsExactly(2, 2);
	}

	@ParameterizedTest
	@CsvSource({
			"COSMETICS, INGREDIENT_LIST, 수분 크림, '전성분: 정제수, 향료', '정제수, 향료'",
			"FOOD, RAW_MATERIALS, 딸기 우유, '원재료: 우유, 향료', '원재료: 우유, 향료'",
			"FOOD, NUTRITION, 딸기 우유, 영양정보: 다이어트 효과, 영양정보: 다이어트 효과"
	})
	void codeFilledSectionsAreNeverRewrittenOrDroppedSoTheFailureStays(PageCategory category, SectionKind target,
			String name, String fact, String expected) {
		// 브랜드 금지어 또는 식품 오인 표현이 코드로 옮긴 글에 있으면 AI가 고치거나 자동으로 빼지 않는다.
		var brand = new ProductSheet.Brand(Samples.BRAND_ID, "온기로", new ProductSheet.Tone(true, false, "차분함"), List.of("향료"), "#E8A87C");
		var product = new ProductSheet.Product(Samples.PRODUCT_ID, Samples.BRAND_ID, name, "25000", "25,000원", null, null, null, null);
		var sheet = new ProductSheet(brand, product, List.of(new ProductSheet.Fact(UUID.randomUUID(), "fact_01", fact, "라벨")), List.of());
		ProductSheets catalog = mock(ProductSheets.class);
		when(catalog.sheet(any(), any())).thenReturn(sheet);
		var maker = new MakePage(store, catalog, ai, new PageImages(s -> List.of(new byte[] { 1 }), new PageFiles() {
			public List<String> write(UserId user, UUID pageId, List<byte[]> jpegs) { return List.of("a.jpg"); }
			public void delete(List<String> paths) { }
			public byte[] photo(String storagePath) { return new byte[0]; }
		}), usages, new BlogPhotos(query -> List.of()));
		ai.written = new PageDraft(name, List.of(new Section(SectionKind.HERO, null, null, List.of(text("아침에 만나요."))),
				new Section(SectionKind.FEATURE, null, null, List.of(text("향료 냄새가 은은해요.")))));
		Page page = Page.requested(UUID.randomUUID(), Samples.BRAND_ID, Samples.PRODUCT_ID, PageKind.DETAIL,
				PageOptions.defaults().withCategory(category));
		store.insert(USER, page);
		// AI가 코드로 채운 블록까지 고쳐 보내도 적용하지 않는다
		ai.fixes = List.of(new PageWriterAi.Fix(1, 0, text("은은한 느낌이에요.")), new PageWriterAi.Fix(2, 0, text("정제수")));

		Page done = maker.make(USER, page.id(), stages::add);

		int at = done.draft().sections().stream().map(Section::kind).toList().indexOf(target);
		assertThat(done.draft().sections().get(at).blocks()).extracting(Block::text).containsExactly(expected);
		// 다시 쓰기 요청에는 AI가 쓴 블록만 들어간다
		assertThat(ai.repairCalls).singleElement().satisfies(calls -> assertThat(calls).allSatisfy(f -> assertThat(f.sectionIndex()).isNotEqualTo(at)));
		assertThat(done.dropped()).extracting(Dropped::text).doesNotContain(expected);
		// 걸린 지적은 실패로 남아 내보내기가 막힌다
		assertThat(done.report().failures()).anySatisfy(f -> {
			assertThat(f.rule()).isEqualTo(target == SectionKind.NUTRITION ? Rule.MEDICAL : Rule.FORBIDDEN);
			assertThat(f.sectionIndex()).isEqualTo(at);
		});
		assertThat(done.exportable()).isFalse();
	}
}
