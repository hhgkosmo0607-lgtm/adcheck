package app.adcheck.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import app.adcheck.catalog.domain.DocumentFacts.Page;
import app.adcheck.catalog.domain.DocumentFacts.Proposal;
import app.adcheck.shared.domain.number.KoreanNumbers;

/** 문서 사실 후보의 인용·숫자 검증과 쪽 묶기. */
class DocumentFactsTest {

	private final DocumentFacts rules = new DocumentFacts(new KoreanNumbers());
	private final Map<String, String> pages = Map.of(
			"1쪽", "온기로 텀블러 소개\n보온 유지 시간: 24시간 (자체 시험)\n무게 280g, 용량 480ml",
			"2쪽", "정가 32,000원. 색상은 세 가지입니다.");

	private boolean kept(String statement, String quote, String locator, Set<String> seen) {
		return rules.judge(new Proposal(statement, quote, locator), pages, seen).isPresent();
	}

	@Test
	void keepsFactWhoseQuoteIsOnThatPageAndHoldsItsNumbers() {
		var kept = rules.judge(new Proposal("온기로 텀블러는  24시간 보온된다", "보온 유지 시간: 24시간", "1쪽"), pages, new HashSet<>());
		assertThat(kept).hasValueSatisfying(k -> {
			assertThat(k.content()).isEqualTo("온기로 텀블러는 24시간 보온된다");
			assertThat(k.quote()).isEqualTo("보온 유지 시간: 24시간");
			assertThat(k.locator()).isEqualTo("1쪽");
		});
		// 띄어쓰기와 줄바꿈은 무시한다
		assertThat(kept("무게는 280g이다", "무게280g,용량 480ml", "1쪽", new HashSet<>())).isTrue();
		// 숫자가 없는 사실도 인용이 있으면 남긴다
		assertThat(kept("색상은 세 가지다", "색상은 세 가지입니다", "2쪽", new HashSet<>())).isTrue();
	}

	@Test
	void dropsInventedQuoteWrongPageAndNumbersOutsideTheQuote() {
		var seen = new HashSet<String>();
		// 문서에 없는 인용
		assertThat(kept("보온 36시간", "보온 유지 시간: 36시간", "1쪽", seen)).isFalse();
		// 다른 쪽에 있는 인용, 없는 쪽
		assertThat(kept("정가는 32,000원이다", "정가 32,000원", "1쪽", seen)).isFalse();
		assertThat(kept("정가는 32,000원이다", "정가 32,000원", "9쪽", seen)).isFalse();
		// 문장의 숫자가 인용 안에 없다
		assertThat(kept("무게 280g, 정가 32,000원", "무게 280g", "1쪽", seen)).isFalse();
		assertThat(kept("보온 12시간", "보온 유지 시간: 24시간", "1쪽", seen)).isFalse();
		// 너무 짧은 인용, 빈 문장
		assertThat(kept("무게 280g", "280", "1쪽", seen)).isFalse();
		assertThat(kept(" ", "무게 280g", "1쪽", seen)).isFalse();
		assertThat(rules.judge(null, pages, seen)).isEmpty();
		assertThat(seen).isEmpty();
	}

	@Test
	void dropsWhatTheListAlreadyHas() {
		var seen = new HashSet<>(Set.of(DocumentFacts.squash("무게 280g")));
		assertThat(kept("무게  280g", "무게 280g", "1쪽", seen)).isFalse();
		assertThat(kept("정가는 32,000원이다", "정가 32,000원", "2쪽", seen)).isTrue();
		// 같은 후보가 두 번 오면 한 번만 남긴다
		assertThat(kept("정가는 32,000원이다", "정가 32,000원", "2쪽", seen)).isFalse();
	}

	@Test
	void chunksPagesByCharacterBudget() {
		String big = "가".repeat(5_000);
		var chunks = DocumentFacts.chunks(List.of(new Page("1쪽", big), new Page("2쪽", big), new Page("3쪽", big),
				new Page("4쪽", "나".repeat(20_000))));
		assertThat(chunks).hasSize(3);
		assertThat(chunks.get(0)).extracting(Page::locator).containsExactly("1쪽", "2쪽");
		assertThat(chunks.get(1)).extracting(Page::locator).containsExactly("3쪽");
		// 한 쪽이 한도보다 길면 앞부분만 보낸다
		assertThat(chunks.get(2).getFirst().text()).hasSize(DocumentFacts.CHUNK_CHARS);
		assertThat(DocumentFacts.chunks(List.of())).isEmpty();
	}

	@Test
	void priceComesFromAPriceFactWithOneWonAmount() {
		var price = new DocumentFacts.Kept("미니 토트백의 가격은 45,000원이다", "미니 토트백 | 45,000원 | 면 캔버스", "시트 가격표");
		var weight = new DocumentFacts.Kept("미니 토트백의 무게는 320g이다", "320g", "시트 가격표");
		assertThat(DocumentFacts.price(List.of(weight, price))).contains("45,000원");
		// 가격 사실이 없으면, 또는 금액이 둘 이상이면(정가와 할인가) 정하지 않는다
		assertThat(DocumentFacts.price(List.of(weight))).isEmpty();
		var two = new DocumentFacts.Kept("판매가는 39,000원이다", "정가 45,000원 → 판매가 39,000원", "1쪽");
		assertThat(DocumentFacts.price(List.of(two))).isEmpty();
		assertThat(DocumentFacts.price(List.of(
				new DocumentFacts.Kept("가격은 9900원", "가격 9900 원", "1쪽")))).contains("9900원");
	}
}
