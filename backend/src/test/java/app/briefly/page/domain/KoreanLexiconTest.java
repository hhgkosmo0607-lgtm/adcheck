package app.briefly.page.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;

import org.junit.jupiter.api.Test;

/** 낱말 목록: 최상급을 넓게 잡고, 긴 글에서도 메모 찾기가 멈추지 않는다. */
class KoreanLexiconTest {

	private final KoreanLexicon words = new KoreanLexicon();

	@Test
	void superlativesIgnoreCaseAndCoverCommonForms() {
		assertThat(words.superlatives("NO.1 텀블러, 국내 최대 용량")).containsExactlyInAnyOrder("NO.1", "국내 최대");
		assertThat(words.superlatives("가장 좋은 선택, 제일 오래가요")).containsExactlyInAnyOrder("가장", "제일");
		assertThat(words.superlatives("최강 보온, 최다 판매, 최상급 원단")).containsExactlyInAnyOrder("최강", "최다", "최상");
		assertThat(words.superlatives("가장자리까지 꼼꼼하게, 최대 24시간")).isEmpty();
	}

	@Test
	void leftoversAreStillFound() {
		assertThat(words.leftovers("(사진 넣을 자리) 그리고 [이미지 삽입] TODO (가격 확인 필요)")).hasSize(4);
	}

	@Test
	void leftoverSearchStaysFastOnHostileText() {
		// 닫는 괄호 없이 여는 괄호만 되풀이하면 예전 식은 몇 분씩 걸렸다
		String hostile = "(사진".repeat(5_000) + "[이미지".repeat(2_000) + "{{".repeat(2_000) + "(확인 필요".repeat(2_000);
		assertTimeoutPreemptively(Duration.ofSeconds(2), () -> words.leftovers(hostile));
	}
}
