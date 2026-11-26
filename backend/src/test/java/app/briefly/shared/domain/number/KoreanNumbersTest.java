package app.briefly.shared.domain.number;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 숫자 읽기: 애드체크의 한글 단위 사례를 셀러의 상품 문장(가격·할인율·용량·수량)으로 옮겼다. */
class KoreanNumbersTest {

	private final NumberReader numbers = new KoreanNumbers();

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"정가는 2백만 원입니다.|2000000|원",
			"한 달 구독료 3만 5천 원|35000|원",
			"누적 판매액 1억 2천만 원|120000000|원",
			"세트 가격 30만원|300000|원",
			"기부금 1억 원|100000000|원",
			"배송비 5천 원|5000|원",
			"텀블러 29,000원|29000|원",
			"첫 구매 30% 할인|30|%",
			"면 함량 12.5퍼센트|12.5|%",
			"공연장 좌석 2천 석|2000|석",
			"누적 판매 3천 개를 넘었습니다.|3000|개",
			"후기 1,000여 개|1000|개",
			"한 상자 24개입|24|개",
			"용량 1,200ml|1200|ml",
			"넉넉한 1.2L 용량|1200|ml",
			"무게 280g|280|g",
			"한 포대 2kg|2000|g",
			"두께 0.5mm|0.5|mm",
			"길이 15cm|150|mm",
			"보온 12시간|12|시간",
			"배터리 5000mAh|5000|mAh",
			"사용 기간 12개월|12|개월"
	})
	void koreanUnitsAreRead(String text, String amount, String unit) {
		var first = numbers.read(text).getFirst();
		assertThat(first.amount()).isEqualByComparingTo(new BigDecimal(amount));
		assertThat(first.unit()).isEqualTo(unit);
		assertThat(first.checked()).isTrue();
	}

	@Test
	void twoPartMoneyIsReadOnce() {
		assertThat(numbers.read("월 3만 5천 원에 30% 할인, 500ml 2병")).extracting(NumberReader.Reading::text)
				.containsExactly("3만 5천 원", "30%", "500ml", "2병");
	}

	@Test
	void sameValueInDifferentNotationHasSameKey() {
		assertThat(numbers.values(List.of("1.2L"))).isEqualTo(numbers.values(List.of("용량 1,200 ml")));
		assertThat(numbers.values(List.of("3만 5천 원"))).isEqualTo(numbers.values(List.of("35,000원")));
		assertThat(numbers.values(List.of("2kg"))).isNotEqualTo(numbers.values(List.of("2g")));
	}

	@Test
	void smallCountsDatesAndLookalikesAreNotChecked() {
		// 작은 개수는 글에 흔해서 대조하지 않는다
		assertThat(numbers.checked("3개 색상, 2명이 쓰기 좋아요")).isEmpty();
		assertThat(numbers.checked("색상 12종")).hasSize(1);
		// 날짜·나이대·'원'으로 시작하는 낱말은 숫자로 읽지 않는다
		assertThat(numbers.read("2026년 5월 12일 출시")).isEmpty();
		assertThat(numbers.read("20대 직장인")).isEmpty();
		assertThat(numbers.read("오가닉 코튼 100 원단")).isEmpty();
		// ml을 m으로 잘못 읽지 않는다
		assertThat(numbers.read("500ml")).extracting(NumberReader.Reading::unit).containsExactly("ml");
		assertThat(numbers.read("")).isEmpty();
		assertThat(numbers.read(null)).isEmpty();
	}
}
