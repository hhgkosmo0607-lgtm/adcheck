package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** 단가표로 비용 계산: Claude 기본 단가, 캐시 읽기·쓰기, 설정으로 더한 모델, 모르는 모델은 null. */
class ModelPricesTest {

	@Test
	void claudeDefaultsPerMillionTokens() {
		var prices = new ModelPrices(null);
		// 입력 100만 × $4 + 출력 100만 × $20
		assertThat(prices.cost("claude-opus-5-5", 1_000_000, 0, 0, 1_000_000)).isEqualByComparingTo("24");
		assertThat(prices.cost("claude-sonnet-5-5", 1_000_000, 0, 0, 1_000_000)).isEqualByComparingTo("12");
		assertThat(prices.cost("claude-haiku-5-5", 1_000_000, 0, 0, 1_000_000)).isEqualByComparingTo("0.60");
	}

	@Test
	void cacheReadIsCheapAndCacheWriteCostsMore() {
		var prices = new ModelPrices("");
		// 새 입력 100 × 4 + 캐시 읽기 2000 × 0.20 + 캐시 쓰기 400 × 4 × 1.25 + 출력 50 × 20 = 3800 (100만 분의 1 달러)
		assertThat(prices.cost("claude-opus-5-5", 100, 2000, 400, 50)).isEqualByComparingTo("0.0038");
		// 캐시 읽기 단가를 모르는 모델은 입력 단가로 셈한다 (낮게 잡지 않는다)
		assertThat(prices.cost("claude-haiku-5-5", 0, 1_000_000, 0, 0)).isEqualByComparingTo("0.10");
	}

	@Test
	void unknownModelHasNoCostAndDatedNameMatchesItsBase() {
		var prices = new ModelPrices(null);
		assertThat(prices.cost("some-openai-model", 1000, 0, 0, 1000)).isNull();
		assertThat(prices.cost(null, 1000, 0, 0, 1000)).isNull();
		assertThat(prices.cost("claude-opus-5-5-20261001", 1_000_000, 0, 0, 0)).isEqualByComparingTo("4");
	}

	@Test
	void extraPricesComeFromSettings() {
		var prices = new ModelPrices("model-a=1.5/6/0.15, model-b=2/8");
		assertThat(prices.cost("model-a", 1_000_000, 1_000_000, 0, 1_000_000)).isEqualByComparingTo("7.65");
		assertThat(prices.cost("model-b", 1_000_000, 0, 0, 1_000_000)).isEqualByComparingTo("10");
		assertThat(prices.cost("claude-opus-5-5", 1_000_000, 0, 0, 0)).isEqualByComparingTo("4");
		assertThatThrownBy(() -> new ModelPrices("model-c=1")).isInstanceOf(IllegalArgumentException.class);
	}
}
