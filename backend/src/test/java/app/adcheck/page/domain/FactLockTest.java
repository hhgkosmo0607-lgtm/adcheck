package app.adcheck.page.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 사실 잠금: 네 가지 사유로 블록을 빼고, 맞는 블록과 코드가 채운 구역은 그대로 둔다. */
class FactLockTest {

	private final FactLock lock = new FactLock(PageLanguage.KOREAN);
	private final Grounds grounds = new Grounds(List.of(
			new Fact("fact_01", "보온 12시간", "자체 시험 결과"),
			new Fact("fact_02", "무게 280g", "실측"),
			new Fact("fact_03", "2025 굿디자인 어워드에서 최고 등급", "수상 내역")),
			List.of("온기로 텀블러 480ml", "29,000원", "용량 480ml"));

	private static Block text(String text, String... ids) {
		return new Block(BlockType.TEXT, text, List.of(ids));
	}

	private FactLock.Locked lockOne(Block block) {
		return lock.lock(new PageDraft("온기로 텀블러", List.of(new Section(SectionKind.BODY, null, null, List.of(block)))), grounds, "대신 제목");
	}

	@Test
	void priceFactCanCorrectAnIdEvenWithoutAProductPrice() {
		var basis = new Grounds(List.of(new Fact("a", "무게 280g", ""), new Fact("b", "가격 39,000원", "")), List.of());
		var draft = new PageDraft("제품", List.of(new Section(SectionKind.CLOSING, null, null,
				List.of(text("가격은 39,000원입니다.", "a")))));
		assertThat(lock.lock(draft, basis, "제품").draft().block(0, 0)).contains(text("가격은 39,000원입니다.", "b"));
	}

	@Test
	void preservesAnUnparsedPriceAndEvidenceOnlySupport() {
		var basis = new Grounds(List.of(new Fact("a", "판매가 39000", ""), new Fact("b", "기본 가격", "39,000원")),
				List.of("39,000원"));
		var block = text("가격은 39,000원이에요.", "a", "b");
		var draft = new PageDraft("제품", List.of(new Section(SectionKind.CLOSING, null, null, List.of(block))));
		assertThat(lock.lock(draft, basis, "제품").draft().block(0, 0)).contains(block);
	}

	@Test
	void simpleQuantityMustMatchTheAttributeAndUnit() {
		var basis = new Grounds(List.of(new Fact("a", "무게 480g", ""), new Fact("b", "용량 0.48L", ""),
				new Fact("c", "증정품 480ml", "")), List.of("용량 480ml"));
		var draft = new PageDraft("제품", List.of(new Section(SectionKind.FEATURE, null, null,
				List.of(text("용량은 480ml입니다.", "a")))));
		assertThat(lock.lock(draft, basis, "제품").draft().block(0, 0).orElseThrow().factIds()).containsExactly("b");
	}

	@Test
	void onlyPriceFactsBelongOnAStandalonePrice() {
		var basis = new Grounds(List.of(new Fact("a", "노트북 수납 가능", ""), new Fact("b", "안쪽 주머니", ""),
				new Fact("price", "판매가 3만 9천 원", "")), List.of("39,000원"));
		var draft = new PageDraft("제품", List.of(
				new Section(SectionKind.CLOSING, null, null, List.of(text("가격은 39,000원이에요.", "a", "b"))),
				new Section(SectionKind.FEATURE, null, null, List.of(text("판매가: 39000원", "price", "a")))));
		var result = lock.lock(draft, basis, "제품");
		assertThat(result.dropped()).isEmpty();
		assertThat(result.draft().block(0, 0).orElseThrow().factIds()).containsExactly("price");
		assertThat(result.draft().block(1, 0).orElseThrow().factIds()).containsExactly("price");
	}

	@Test
	void priceFromProductAloneDoesNotNeedUnrelatedFacts() {
		var result = lockOne(text("가격은 29,000원입니다.", "fact_01", "fact_02"));
		assertThat(result.draft().block(0, 0).orElseThrow().factIds()).isEmpty();
	}

	@Test
	void preservesGroundsForOtherClaimsAndRejectsUnknownIds() {
		for (String sentence : List.of("12시간 보온에 가격은 29,000원이에요.", "따뜻함이 오래가요. 가격은 29,000원입니다.",
				"29,000원에 가벼운 제품을 만나 보세요.", "가격은 29,000원, 무게는 280g입니다.")) {
			var original = text(sentence, "fact_01", "fact_02");
			assertThat(lockOne(original).draft().block(0, 0)).contains(original);
		}
		assertThat(lockOne(text("가격은 29,000원이에요.", "unknown")).dropped()).hasSize(1);
		assertThat(lockOne(text("가격은 99,000원이에요.", "fact_01")).dropped()).hasSize(1);
	}

	@Test
	void unknownFactIdIsDropped() {
		var locked = lockOne(text("오래 따뜻해요.", "fact_09"));
		assertThat(locked.draft().sections()).isEmpty();
		assertThat(locked.dropped()).singleElement().satisfies(d -> {
			assertThat(d.text()).isEqualTo("오래 따뜻해요.");
			assertThat(d.reason()).contains("fact_09", "사실 목록에 없습니다");
		});
	}

	@Test
	void numberMissingFromCitedFactIsDropped() {
		assertThat(lockOne(text("보온이 24시간 이어져요.", "fact_01")).dropped()).singleElement()
				.satisfies(d -> assertThat(d.reason()).contains("근거 사실에 없는 숫자", "24시간"));
		// 다른 사실에 있는 숫자라도 붙인 근거에 없으면 뺀다
		assertThat(lockOne(text("무게는 280g이에요.", "fact_01")).dropped()).hasSize(1);
	}

	@Test
	void superlativeWithoutBackingFactIsDropped() {
		assertThat(lockOne(text("업계 최고 보온력이에요.", "fact_01")).dropped()).singleElement()
				.satisfies(d -> assertThat(d.reason()).contains("근거 없는 최상급", "최고"));
		// 근거 사실 문장에 그 낱말이 있으면 남긴다
		assertThat(lockOne(text("굿디자인 어워드 최고 등급을 받았어요.", "fact_03")).dropped()).isEmpty();
	}

	@Test
	void claimWithoutFactIdsIsDropped() {
		assertThat(lockOne(text("12시간 동안 따뜻해요.")).dropped()).singleElement()
				.satisfies(d -> assertThat(d.reason()).contains("근거 번호가 없습니다", "12시간"));
		assertThat(lockOne(text("보온 효과가 뛰어나요.")).dropped()).singleElement()
				.satisfies(d -> assertThat(d.reason()).contains("효과"));
		assertThat(lockOne(text("누구보다 오래가요.")).dropped()).hasSize(1);
	}

	@Test
	void backedBlocksAndPlainConnectingSentencesStay() {
		// 표기가 달라도 같은 값이면 통과한다
		assertThat(lockOne(text("아침에 담은 커피가 12 시간 뒤에도 따뜻해요.", "fact_01")).dropped()).isEmpty();
		// 주장이 없는 연결 문장은 근거 없이 둔다
		assertThat(lockOne(text("출근길에 이런 고민 있으셨죠?")).dropped()).isEmpty();
		// 제품 정보(가격·상세 정보)에 있는 숫자는 근거 번호 없이도 쓸 수 있다
		assertThat(lockOne(text("가격은 29,000원, 용량은 480ml예요.")).dropped()).isEmpty();
		// 작은 개수는 대조하지 않는다
		assertThat(lockOne(text("색상은 3가지예요.")).dropped()).isEmpty();
	}

	@Test
	void codeFilledSectionsAndTitlesAreHandledSeparately() {
		var draft = new PageDraft("세상에서 유일한 텀블러", List.of(
				new Section(SectionKind.FEATURE, "보온 48시간", null, List.of(text("오래 따뜻해요.", "fact_01"))),
				new Section(SectionKind.FEATURE, "빈 구역", null, List.of(text("무게가 999g이에요.", "fact_02"))),
				new Section(SectionKind.SPECS, "상세 정보", null, List.of(BlockType.row("용량", "999ml")))));
		var locked = lock.lock(draft, grounds, "온기로 텀블러");
		// 제목은 제품 이름으로 바꾸고, 틀린 구역 제목은 비우고, 블록이 남지 않은 구역은 지운다
		assertThat(locked.draft().title()).isEqualTo("온기로 텀블러");
		assertThat(locked.draft().sections()).extracting(Section::kind).containsExactly(SectionKind.FEATURE, SectionKind.SPECS);
		assertThat(locked.draft().sections().getFirst().heading()).isNull();
		// 코드가 제품 정보로 채운 구역은 보지 않는다
		assertThat(locked.draft().sections().getLast().blocks()).hasSize(1);
		assertThat(locked.dropped()).extracting(Dropped::text).containsExactlyInAnyOrder("세상에서 유일한 텀블러", "보온 48시간", "무게가 999g이에요.");
	}

	@Test
	void failedFindingsCanBeDropped() {
		var draft = new PageDraft("온기로", List.of(new Section(SectionKind.BODY, "제목", null,
				List.of(text("좋은 글"), text("TODO 나중에 쓰기")))));
		var report = new PageReport(List.of(Finding.fail(Rule.LEFTOVER, 0, 1, "TODO", null, "작업 메모가 남아 있습니다: TODO")));
		var cleaned = FactLock.dropFailed(draft, report, "온기로");
		assertThat(cleaned.draft().sections().getFirst().blocks()).extracting(Block::text).containsExactly("좋은 글");
		assertThat(cleaned.dropped()).singleElement().satisfies(d -> assertThat(d.reason()).contains("작업 메모"));
	}

	@Test
	void codeFilledSectionsAreNotDroppedEvenWhenTheyFail() {
		var draft = new PageDraft("크림", List.of(new Section(SectionKind.HERO, null, null, List.of(text("향료가 은은해요"))),
				new Section(SectionKind.INGREDIENT_LIST, "전성분", null, List.of(text("정제수, 향료")))));
		var report = new PageReport(List.of(Finding.fail(Rule.FORBIDDEN, 0, 0, "향료", null, "금지"),
				Finding.fail(Rule.FORBIDDEN, 1, 0, "향료", null, "금지")));
		var cleaned = FactLock.dropFailed(draft, report, "크림");
		// AI가 쓴 블록은 빼고, 코드가 옮긴 전성분은 그대로 둔다 (셀러가 원본이나 금지어를 고치게 한다)
		assertThat(cleaned.draft().sections()).extracting(Section::kind).containsExactly(SectionKind.INGREDIENT_LIST);
		assertThat(cleaned.draft().sections().getFirst().blocks()).extracting(Block::text).containsExactly("정제수, 향료");
		assertThat(cleaned.dropped()).extracting(Dropped::text).containsExactly("향료가 은은해요");
	}
}
