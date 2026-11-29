package app.adcheck.platform.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 모델별 단가표로 호출 한 번의 비용(USD)을 계산한다. 응답에 비용이 없는 직접 제공자(Claude·OpenAI)에 쓴다.
 * 단가는 100만 토큰당 USD. 기본 표에는 Claude만 있고, 그 밖의 모델은 설정(LLM_PRICES)으로 받는다.
 * 표에 없는 모델의 비용은 모른다고 보고 null을 돌려준다 (지어내지 않는다).
 */
public final class ModelPrices {

	/** @param cacheRead 캐시에서 읽은 입력의 단가. 모르면 null (그때는 입력 단가로 셈해 비용을 낮게 잡지 않는다) */
	public record Price(BigDecimal input, BigDecimal output, BigDecimal cacheRead) {
	}

	private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);
	/** 캐시에 쓰는 입력은 입력 단가의 1.25배 (5분 캐시) */
	private static final BigDecimal CACHE_WRITE = new BigDecimal("1.25");
	private static final Map<String, Price> DEFAULTS = Map.of(
			"claude-opus-5-5", price("4", "20", "0.20"),
			"claude-sonnet-5-5", price("2", "10", "0.10"),
			"claude-haiku-5-5", price("0.10", "0.50", null));

	private final Map<String, Price> prices = new LinkedHashMap<>(DEFAULTS);

	/** @param extra "모델=입력/출력[/캐시읽기]"를 쉼표로 이은 글. 비어 있으면 기본 표만 쓴다 */
	public ModelPrices(String extra) {
		if (extra == null || extra.isBlank()) return;
		for (String item : extra.split(",")) {
			if (item.isBlank()) continue;
			String[] pair = item.strip().split("=", 2);
			String[] parts = pair.length == 2 ? pair[1].strip().split("/") : new String[0];
			if (parts.length < 2 || parts.length > 3 || pair[0].isBlank()) {
				throw new IllegalArgumentException("단가 설정을 읽지 못했습니다 (모델=입력/출력[/캐시읽기]): " + item.strip());
			}
			prices.put(pair[0].strip(), price(parts[0].strip(), parts[1].strip(), parts.length == 3 ? parts[2].strip() : null));
		}
	}

	/**
	 * @param input      캐시와 무관하게 새로 읽은 입력 토큰
	 * @param cacheRead  캐시에서 읽은 입력 토큰
	 * @param cacheWrite 이번에 캐시에 쓴 입력 토큰
	 * @param output     출력 토큰 (생각 토큰 포함)
	 * @return 비용(USD). 단가표에 없는 모델이면 null
	 */
	public BigDecimal cost(String model, long input, long cacheRead, long cacheWrite, long output) {
		Price p = find(model);
		if (p == null) return null;
		BigDecimal readPrice = p.cacheRead() != null ? p.cacheRead() : p.input();
		BigDecimal total = p.input().multiply(BigDecimal.valueOf(input))
				.add(readPrice.multiply(BigDecimal.valueOf(cacheRead)))
				.add(p.input().multiply(CACHE_WRITE).multiply(BigDecimal.valueOf(cacheWrite)))
				.add(p.output().multiply(BigDecimal.valueOf(output)));
		return total.divide(MILLION, 6, RoundingMode.HALF_UP);
	}

	/** 이름이 같은 줄, 없으면 이름의 앞부분이 맞는 가장 긴 줄 (응답의 모델 이름에 날짜가 붙어 올 때) */
	private Price find(String model) {
		if (model == null) return null;
		Price exact = prices.get(model);
		if (exact != null) return exact;
		return prices.entrySet().stream().filter(e -> model.startsWith(e.getKey() + "-"))
				.max(Comparator.comparingInt(e -> e.getKey().length())).map(Map.Entry::getValue).orElse(null);
	}

	private static Price price(String input, String output, String cacheRead) {
		return new Price(new BigDecimal(input), new BigDecimal(output), cacheRead == null ? null : new BigDecimal(cacheRead));
	}
}
