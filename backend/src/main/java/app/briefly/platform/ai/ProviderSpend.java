package app.briefly.platform.ai;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 제공자별 지출 합 (지출 한도 판단용). 크레딧은 서비스 전체가 함께 쓰므로 모든 사용자의 기록을 더한다.
 * 그래서 사용자 조건 없이 읽는 운영자 조회이고, 합계만 돌려주며 개별 기록·사용자 정보는 꺼내지 않는다.
 */
@Repository
public class ProviderSpend implements ProviderBudget.SpendSource {
	private final JdbcClient jdbc;

	public ProviderSpend(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	@Override
	public Map<String, BigDecimal> since(Instant from) {
		var out = new HashMap<String, BigDecimal>();
		jdbc.sql("""
				select provider, coalesce(sum(cost_usd), 0) from ai_usage
				where created_at >= :from and provider is not null group by provider
				""").param("from", Timestamp.from(from))
				.query(rs -> { out.put(rs.getString(1), rs.getBigDecimal(2)); });
		return out;
	}
}
