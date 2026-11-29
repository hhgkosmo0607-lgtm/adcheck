package app.adcheck.ad.domain.context;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 혼합형 특징 카드는 쓰임이 보이는 사실을 숫자 사양·소재·색보다 먼저 쓴다 */
class AdFactUseTest {
	private static AdFact fact(String content) {
		return new AdFact(UUID.randomUUID(), "fact_01", content, "판매 페이지");
	}

	@ParameterizedTest
	@ValueSource(strings = {"측면 메쉬 포켓", "노트북 수납용 내부 슬리브", "조절 가능한 가슴 스트랩", "상단 그랩 핸들 설계", "FC0 DWR 발수 마감"})
	void useFacts(String content) {
		assertThat(fact(content).showsUse()).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"폴리에스터 100% 원단", "길이 45cm 백팩", "700g 무게", "블랙 컬러 백팩", "16L 용량 데이팩"})
	void specFacts(String content) {
		assertThat(fact(content).showsUse()).isFalse();
	}
}
