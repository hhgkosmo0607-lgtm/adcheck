package app.briefly.shared.domain.number;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 글에서 대조할 숫자(돈·%·규격 수치·개수)를 읽는다. 언어마다 구현을 갈아 끼운다. */
public interface NumberReader {

	/** 글에 나온 순서대로. 날짜와 목록 번호는 읽지 않는다 */
	List<Reading> read(String text);

	/** 사실과 대조해야 하는 숫자만 */
	default List<Reading> checked(String text) {
		return read(text).stream().filter(Reading::checked).toList();
	}

	/** 글들에 나온 대조할 숫자의 값 모음 (같은 값인지 비교할 때 쓴다) */
	default Set<String> values(List<String> texts) {
		return texts.stream().flatMap(t -> checked(t).stream()).map(Reading::key).collect(Collectors.toSet());
	}

	/**
	 * 읽은 숫자 하나.
	 *
	 * @param amount  기본 단위로 바꾼 값 (3만 5천 원 → 35000, 1.2L → 1200)
	 * @param unit    기본 단위 (원, %, ml, g, mm, 개 …)
	 * @param text    글에 적힌 그대로
	 * @param start   글에서의 위치
	 * @param checked 사실과 대조할 숫자인지. 돈·%·규격 수치는 늘 대조하고, 작은 개수("3단계", "2명")는 넘어간다
	 */
	record Reading(BigDecimal amount, String unit, String text, int start, boolean checked) {

		/** 같은 값인지 비교하는 열쇠 ("35000원") */
		public String key() {
			return amount.stripTrailingZeros().toPlainString() + unit;
		}
	}
}
