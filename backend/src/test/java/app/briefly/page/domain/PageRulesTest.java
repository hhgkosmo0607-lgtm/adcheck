package app.briefly.page.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 규칙 검수: 규칙마다 통과와 실패, 바꿀 값(suggest) 채우기, AI 의미 검수 지적의 자리 찾기. */
class PageRulesTest {

	private final PageRules rules = new PageRules(PageLanguage.KOREAN);
	private final Grounds grounds = new Grounds(List.of(
			new Fact("fact_01", "보온 12시간", "자체 시험 결과"),
			new Fact("fact_02", "무게 280g, 용량 480ml", "실측"),
			new Fact("fact_03", "판매량 1위 텀블러", "2025 자사몰 집계")),
			List.of("온기로 텀블러", "29,000원"));
	private final TermFinder medical = text -> text.contains("치료") ? List.of("치료") : List.of();

	private static Block text(String text, String... ids) {
		return new Block(BlockType.TEXT, text, List.of(ids));
	}

	private PageReport check(String title, Block... blocks) {
		return rules.check(new PageDraft(title, List.of(new Section(SectionKind.BODY, "오래 따뜻하게", null, List.of(blocks)))), grounds,
				List.of("스타 벅스"), medical);
	}

	private static List<Rule> failedRules(PageReport report) {
		return report.failures().stream().map(Finding::rule).toList();
	}

	@Test
	void cleanDraftPasses() {
		var report = check("온기로 텀블러 이야기", text("아침에 담은 커피가 12시간 뒤에도 따뜻해요.", "fact_01"), text("출근길에 챙겨 보세요."),
				text("가격은 29,000원이에요."), text("판매량 1위 텀블러예요.", "fact_03"));
		assertThat(report.findings()).isEmpty();
		assertThat(report.passed()).isTrue();
	}

	@Test
	void wrongNumberFailsAndSuggestsTheOnlyAnswer() {
		var report = check("온기로", text("보온이 10시간 이어져요.", "fact_01"));
		assertThat(report.passed()).isFalse();
		assertThat(report.findings()).singleElement().satisfies(f -> {
			assertThat(f.rule()).isEqualTo(Rule.NUMBER);
			assertThat(f.severity()).isEqualTo(Severity.FAIL);
			assertThat(f.sectionIndex()).isZero();
			assertThat(f.blockIndex()).isZero();
			assertThat(f.found()).isEqualTo("10시간");
			assertThat(f.suggest()).isEqualTo("12시간");
		});
	}

	@Test
	void suggestIsEmptyWhenFactsGiveNoSingleAnswer() {
		// 근거 사실에 그 단위의 값이 없다
		assertThat(check("온기로", text("무게는 300g이에요.", "fact_01")).findings()).singleElement()
				.satisfies(f -> assertThat(f.suggest()).isNull());
		// 근거 번호가 없으면 사실 목록 전체에서 찾는다: 답이 하나면 넣는다
		assertThat(check("온기로", text("용량은 500ml예요.")).findings()).singleElement()
				.satisfies(f -> assertThat(f.suggest()).isEqualTo("480ml"));
		// 같은 단위의 답이 둘이면 비운다
		var two = new Grounds(List.of(new Fact("fact_01", "보온 12시간, 보냉 24시간", null)), List.of());
		var report = rules.check(new PageDraft("온기로", List.of(new Section(SectionKind.BODY, null, null,
				List.of(text("보온 10시간", "fact_01"))))), two, List.of(), TermFinder.NONE);
		assertThat(report.findings()).singleElement().satisfies(f -> assertThat(f.suggest()).isNull());
	}

	@Test
	void unknownFactLeftoverSuperlativeMedicalForbiddenFail() {
		assertThat(failedRules(check("온기로", text("오래 따뜻해요.", "fact_77")))).containsExactly(Rule.UNKNOWN_FACT);
		assertThat(failedRules(check("온기로", text("여기에 후기를 입력"), text("사진 추가 예정"), text("좋아요 (확인 필요)"), text("TODO"), text("[ ]"))))
				.containsOnly(Rule.LEFTOVER).hasSize(5);
		assertThat(failedRules(check("온기로", text("세상에서 최고예요.", "fact_01")))).containsExactly(Rule.SUPERLATIVE);
		assertThat(failedRules(check("온기로", text("감기를 치료해요.")))).containsExactly(Rule.MEDICAL);
		// 금지 표현은 띄어쓰기를 무시하고 찾는다
		assertThat(check("온기로", text("스타벅스 컵처럼 써요.")).findings()).singleElement().satisfies(f -> {
			assertThat(f.rule()).isEqualTo(Rule.FORBIDDEN);
			assertThat(f.found()).isEqualTo("스타 벅스");
		});
	}

	@Test
	void titleAndHeadingAreCheckedWithMinusOneIndexes() {
		var report = rules.check(new PageDraft("최고의 텀블러", List.of(new Section(SectionKind.BODY, "보온 99시간", null,
				List.of(text("따뜻해요."))))), grounds, List.of(), TermFinder.NONE);
		assertThat(report.findings()).extracting(Finding::rule, Finding::sectionIndex, Finding::blockIndex)
				.containsExactly(tuple(Rule.SUPERLATIVE, -1, -1), tuple(Rule.NUMBER, 0, -1));
	}

	@Test
	void emptyTitleSectionAndDraftFail() {
		var report = rules.check(new PageDraft("", List.of(new Section(SectionKind.BODY, null, null, List.of()))), grounds, List.of(), TermFinder.NONE);
		assertThat(failedRules(report)).containsExactly(Rule.EMPTY, Rule.EMPTY);
		assertThat(failedRules(rules.check(new PageDraft("온기로", List.of()), grounds, null, TermFinder.NONE))).containsExactly(Rule.EMPTY);
	}

	@Test
	void codeFilledSectionsAreCheckedToo() {
		// 코드가 채운 줄도 사람이 고칠 수 있다. 제품 정보·사실에 없는 숫자와 최상급은 걸린다
		var draft = new PageDraft("온기로", List.of(new Section(SectionKind.SPECS, "상세 정보", null,
				List.of(BlockType.row("용량", "999ml"), BlockType.row("소재", "TODO"), BlockType.row("가격", "업계 최저가")))));
		assertThat(failedRules(rules.check(draft, grounds, List.of(), TermFinder.NONE))).containsExactly(Rule.NUMBER, Rule.LEFTOVER,
				Rule.SUPERLATIVE);
	}

	@Test
	void meaningFindingKeepsOnlyQuotedSentences() {
		var draft = new PageDraft("온기로", List.of(new Section(SectionKind.BODY, null, null,
				List.of(text("첫 문장이에요."), text("어떤 음료든 하루 종일 따뜻해요. 좋아요.")))));
		var found = PageRules.meaning(draft, "어떤 음료든 하루종일 따뜻해요.", "사실은 12시간까지만 말합니다");
		assertThat(found).hasValueSatisfying(f -> {
			assertThat(f.rule()).isEqualTo(Rule.MEANING);
			assertThat(f.severity()).isEqualTo(Severity.CHECK);
			assertThat(f.sectionIndex()).isZero();
			assertThat(f.blockIndex()).isEqualTo(1);
		});
		// 글에 없는 문장을 인용한 지적은 버린다
		assertThat(PageRules.meaning(draft, "글에 없는 문장이에요.", "문제")).isEmpty();
		assertThat(PageRules.meaning(draft, "좋", "너무 짧은 인용")).isEmpty();
		// CHECK만 있으면 통과다
		assertThat(new PageReport(List.of(found.get())).passed()).isTrue();
	}

	@Test
	void retiredValueFailsInsteadOfNumberAndSuggestsCurrentValue() {
		var withRetired = new Grounds(List.of(new Fact("fact_01", "보온 24시간", "자체 시험 결과"), new Fact("fact_02", "배터리 8시간", null)),
				List.of("온기로 텀블러"), List.of(new RetiredValue("보온 12시간", "보온 24시간"), new RetiredValue("배터리 8시간", null),
						new RetiredValue("소가죽 손잡이", null)), null);
		var draft = new PageDraft("온기로", List.of(new Section(SectionKind.BODY, null, null, List.of(
				text("보온이 12시간 이어져요.", "fact_01"), text("보온이 24시간 이어져요.", "fact_01"), text("배터리는 8시간 가요.", "fact_02"),
				text("소가죽 손잡이를 달았어요.")))));
		var report = rules.check(draft, withRetired, List.of(), medical);
		assertThat(report.findings()).extracting(Finding::rule, Finding::blockIndex, Finding::found, Finding::suggest).containsExactly(
				tuple(Rule.RETIRED_VALUE, 0, "12시간", "24시간"),
				// 지금 사실에도 있는 값(배터리 8시간)은 이전 값으로 보지 않는다. 숫자 없는 이전 값은 문구가 그대로 있을 때 걸린다
				tuple(Rule.RETIRED_VALUE, 3, "소가죽 손잡이", null));
		assertThat(report.passed()).isFalse();
	}

	@Test
	void requestedNoticeMustStayAndIsNotCheckedAsAClaim() {
		var withNotice = new Grounds(grounds.facts(), grounds.productTexts(), null, List.of("부가세 10% 별도", "질병의 예방·치료를 위한 제품이 아닙니다"));
		var blocks = List.of(text("출근길에 챙겨 보세요."), BlockType.noticeOf("부가세 10% 별도"),
				BlockType.noticeOf("질병의 예방·치료를 위한 제품이 아닙니다"));
		var whole = new PageDraft("온기로", List.of(new Section(SectionKind.CLOSING, null, null, blocks)));
		// 코드가 붙인 고지는 숫자·질병 표현 검사를 받지 않는다
		assertThat(rules.check(whole, withNotice, List.of(), medical).findings()).isEmpty();

		// 고지 블록을 지우면 실패한다
		var removed = rules.check(whole.withoutBlock(0, 1), withNotice, List.of(), medical);
		assertThat(removed.findings()).singleElement().satisfies(f -> {
			assertThat(f.rule()).isEqualTo(Rule.MISSING_NOTICE);
			assertThat(f.severity()).isEqualTo(Severity.FAIL);
			assertThat(f.sectionIndex()).isEqualTo(Finding.NONE);
			assertThat(f.message()).contains("부가세 10% 별도");
		});
		// 요청한 고지가 아닌 안내 블록은 다른 글처럼 검사한다
		var other = new PageDraft("온기로", List.of(new Section(SectionKind.CLOSING, null, null, List.of(BlockType.noticeOf("오늘만 50% 할인")))));
		assertThat(failedRules(rules.check(other, grounds, List.of(), medical))).containsExactly(Rule.NUMBER);
	}
}
