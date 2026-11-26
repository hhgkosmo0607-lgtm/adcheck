package app.briefly.page.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

/** 받은 글 검수: 문장 나누기, 자료와 다른 숫자·이전 값·최상급·작업 메모, 협찬 글의 광고 표시. */
class TextReviewTest {

	private final TextReview review = new TextReview(PageLanguage.KOREAN);
	private final Grounds grounds = new Grounds(List.of(
			new Fact("fact_01", "보온 24시간", "자체 시험 결과"),
			new Fact("fact_02", "무게 280g, 용량 480ml", "실측")),
			List.of("온기로 텀블러", "29,000원"),
			List.of(new RetiredValue("보온 12시간", "보온 24시간"), new RetiredValue("소가죽 손잡이", "실리콘 손잡이")), null);
	private final TermFinder medical = text -> text.contains("치료") ? List.of("치료") : List.of();

	private TextReview.Result run(String text, boolean sponsored) {
		PageDraft draft = TextReview.draft("온기로 텀블러", text);
		return TextReview.result(draft, review.check(draft, sponsored, grounds, List.of("가성비"), medical));
	}

	@Test
	void splitsSentencesAtLineBreaksAndSentenceEnds() {
		assertThat(TextReview.sentences("용량은 1.2L예요. 정말 좋아요!  가격은 29,000원?\n\n다음 줄")).containsExactly("용량은 1.2L예요.", "정말 좋아요!",
				"가격은 29,000원?", "다음 줄");
		assertThat(TextReview.sentences("  \n ")).isEmpty();
	}

	@Test
	void cleanTextPassesWithoutFactNumbers() {
		var result = run("아침에 담은 커피가 24시간 뒤에도 따뜻했어요.\n무게는 280g이라 가볍고 가격은 29,000원이에요.", false);
		assertThat(result.findings()).isEmpty();
		assertThat(result.passed()).isTrue();
	}

	@Test
	void numberDifferentFromFactsFailsWithSuggestion() {
		var result = run("무게는 300g이에요. 용량은 480ml예요.", false);
		assertThat(result.passed()).isFalse();
		assertThat(result.findings()).singleElement().satisfies(l -> {
			assertThat(l.rule()).isEqualTo(Rule.NUMBER);
			assertThat(l.severity()).isEqualTo(Severity.FAIL);
			assertThat(l.sentence()).isEqualTo("무게는 300g이에요.");
			assertThat(l.found()).isEqualTo("300g");
			assertThat(l.suggest()).isEqualTo("280g");
		});
	}

	@Test
	void retiredValueFailsAndSuggestsTheCurrentValue() {
		var result = run("보온이 12시간이나 간대요. 소가죽 손잡이도 마음에 들어요.", false);
		assertThat(result.findings()).extracting(TextReview.Line::rule, TextReview.Line::found, TextReview.Line::suggest).containsExactly(
				tuple(Rule.RETIRED_VALUE, "12시간", "24시간"), tuple(Rule.RETIRED_VALUE, "소가죽 손잡이", "실리콘 손잡이"));
		assertThat(result.findings().getFirst().sentence()).isEqualTo("보온이 12시간이나 간대요.");
		assertThat(result.findings().getFirst().message()).contains("이전 값", "24시간");
	}

	@Test
	void superlativeMedicalForbiddenAndLeftoverFail() {
		var result = run("업계 최고의 텀블러예요.\n감기 치료에 좋아요.\n가성비가 좋아요.\n(사진 넣을 자리)", false);
		assertThat(result.findings()).extracting(TextReview.Line::rule).containsExactly(Rule.SUPERLATIVE, Rule.MEDICAL, Rule.FORBIDDEN,
				Rule.LEFTOVER);
		assertThat(result.findings()).allSatisfy(l -> assertThat(l.sentence()).isNotBlank());
	}

	@Test
	void sponsoredTextNeedsDisclosure() {
		var missing = run("보온이 24시간 간대요.", true);
		assertThat(missing.passed()).isFalse();
		assertThat(missing.findings()).singleElement().satisfies(l -> {
			assertThat(l.rule()).isEqualTo(Rule.DISCLOSURE);
			assertThat(l.severity()).isEqualTo(Severity.FAIL);
			assertThat(l.sentence()).isNull();
		});
		// 협찬 글이 아니면 보지 않는다
		assertThat(run("보온이 24시간 간대요.", false).findings()).isEmpty();
		for (String mark : List.of("이 글은 업체로부터 제품을 제공받아 작성했어요.", "#광고 #텀블러", "[광고] 온기로 텀블러 후기", "광고\n보온이 좋아요.",
				"소정의 원고료를 받았습니다.", "협찬 받은 제품이에요.")) {
			assertThat(run(mark, true).findings()).as(mark).isEmpty();
		}
		// "광고"가 다른 말 속에 있을 뿐이면 표시로 보지 않는다
		assertThat(run("광고 아닌 내돈내산 후기예요.", true).passed()).isFalse();
	}
}
