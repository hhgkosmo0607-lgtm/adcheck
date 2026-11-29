package app.adcheck.platform.ai;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import app.adcheck.platform.ai.ChatLlmClient.Provider;
import app.adcheck.platform.config.LlmRoutingProperties;

/**
 * 제공자별 월 지출 한도. 이번 달(UTC) 사용량 기록의 비용 합을 잠깐(1분) 기억해 두고 한도와 견준다.
 * 80%를 넘으면 TIGHT(양 많은 단계를 싼 경로로), 100%면 EXHAUSTED(그 제공자를 건너뜀). 한도가 없으면 늘 OK.
 * 합을 읽지 못하면 마지막으로 읽은 값을 쓴다 (기록부 장애가 AI 호출을 막지 않게).
 */
final class ProviderBudget {

	enum Level { OK, TIGHT, EXHAUSTED }

	/** 이번 달 제공자별 비용 합 (모든 사용자). 키는 제공자 이름(ANTHROPIC 등) */
	interface SpendSource {
		Map<String, BigDecimal> since(Instant from);
	}

	private static final Logger log = LoggerFactory.getLogger(ProviderBudget.class);
	private static final Duration KEEP = Duration.ofMinutes(1);
	private static final BigDecimal TIGHT_AT = new BigDecimal("0.8");
	private final LlmRoutingProperties routing;
	private final SpendSource source;
	private final Clock clock;
	private final Map<Provider, Level> last = new ConcurrentHashMap<>();
	private volatile Map<String, BigDecimal> spent = Map.of();
	private volatile Instant readAt;
	/** 요금은 나갔지만 사용량 기록에 남지 않은 실패 호출의 비용 (이번 달, 이 서버가 본 것만) */
	private final Map<Provider, BigDecimal> unrecorded = new ConcurrentHashMap<>();
	private volatile YearMonth unrecordedMonth;

	ProviderBudget(LlmRoutingProperties routing, SpendSource source, Clock clock) {
		this.routing = routing;
		this.source = source;
		this.clock = clock;
	}

	BigDecimal limit(Provider provider) {
		return routing.budgetFor(provider.name());
	}

	Level level(Provider provider) {
		BigDecimal limit = limit(provider);
		if (limit == null) return Level.OK;
		BigDecimal used = spent().getOrDefault(provider.name(), BigDecimal.ZERO).add(unrecordedThisMonth(provider));
		Level now = used.compareTo(limit) >= 0 ? Level.EXHAUSTED
				: used.compareTo(limit.multiply(TIGHT_AT)) >= 0 ? Level.TIGHT : Level.OK;
		Level before = last.put(provider, now);
		if (before != now && (before != null || now != Level.OK)) {
			log.warn("AI 지출 한도 {}: 이번 달 ${} / 한도 ${} → {}", provider.label(), used, limit, switch (now) {
				case OK -> "정상 경로로 돌아갑니다";
				case TIGHT -> "80%를 넘어 양 많은 단계(디자인·뽑기·요청 해석)를 자체 GPU로 먼저 보냅니다";
				case EXHAUSTED -> "한도를 다 써서 이 제공자를 건너뛰고 예비로 넘깁니다";
			});
		}
		return now;
	}

	/** 답을 못 쓴 호출의 비용을 더한다. 거절·길이 초과가 이어져도 한도가 듣게 한다 */
	void unrecorded(Provider provider, BigDecimal cost) {
		if (cost == null || cost.signum() <= 0) return;
		unrecordedThisMonth(provider);
		unrecorded.merge(provider, cost, BigDecimal::add);
	}

	private BigDecimal unrecordedThisMonth(Provider provider) {
		YearMonth month = YearMonth.from(clock.instant().atZone(ZoneOffset.UTC));
		if (!month.equals(unrecordedMonth)) {
			unrecorded.clear();
			unrecordedMonth = month;
		}
		return unrecorded.getOrDefault(provider, BigDecimal.ZERO);
	}

	private Map<String, BigDecimal> spent() {
		Instant now = clock.instant();
		if (readAt == null || !now.isBefore(readAt.plus(KEEP))) {
			try {
				spent = Map.copyOf(source.since(YearMonth.from(now.atZone(ZoneOffset.UTC)).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC)));
			} catch (RuntimeException e) {
				log.warn("AI 지출 합을 읽지 못했습니다 (마지막 값으로 판단): {}", e.getMessage());
			}
			readAt = now;
		}
		return spent;
	}
}
