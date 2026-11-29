package app.adcheck.platform.config;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 단계별 경로(LLM_PROVIDER=routed)의 덮어쓰기·지출 한도·단가. LlmProperties와 같은 adcheck.llm 아래에 있다.
 *
 * @param route  단계별 1순위 덮어쓰기 (키는 단계 이름, 값은 provider[:model]. 예: ADCHECK_LLM_ROUTE_COPY=anthropic:claude-sonnet-5-5)
 * @param budget 제공자별 월 지출 한도 USD (키는 anthropic·openai·gpu). 없으면 한도 없음
 * @param prices 모델별 단가 추가·덮어쓰기. "모델=입력/출력/캐시읽기"를 쉼표로 잇는다 (100만 토큰당 USD, 캐시읽기는 생략 가능).
 *               예: LLM_PRICES=some-model=1.5/6/0.15. Claude 단가는 기본으로 들어 있다
 */
@ConfigurationProperties("adcheck.llm")
public record LlmRoutingProperties(Map<String, String> route, Map<String, BigDecimal> budget, String prices) {

	public LlmRoutingProperties {
		route = route == null ? Map.of() : Map.copyOf(route);
		budget = budget == null ? Map.of() : Map.copyOf(budget);
	}

	public static LlmRoutingProperties none() {
		return new LlmRoutingProperties(null, null, null);
	}

	/** 이 단계에 정해 둔 1순위 (provider[:model]). 없으면 null */
	public String routeFor(String stage) {
		return route.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(stage)).map(Map.Entry::getValue)
				.filter(v -> v != null && !v.isBlank()).map(String::strip).findFirst().orElse(null);
	}

	/** 이 제공자의 월 한도. 없거나 0 이하면 null (한도 없음) */
	public BigDecimal budgetFor(String provider) {
		return budget.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(provider)).map(Map.Entry::getValue)
				.filter(v -> v != null && v.signum() > 0).findFirst().orElse(null);
	}
}
