package app.adcheck.platform.ai;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 제공자별 지출 합 (지출 한도 판단용). 크레딧은 서비스 전체가 함께 쓰므로 모든 사용자의 기록을 더한다.
 * 그래서 사용자 조건 없이 읽는 운영자 조회이고, 합계만 돌려주며 개별 기록·사용자 정보는 꺼내지 않는다.
 * 탈퇴한 사용자의 지출은 ai_usage에서 지워지므로 deleted_user_spend(제공자·달별 합, UTC 달)를 더한다.
 * 그 표는 달 단위라 from이 속한 달(UTC)부터 더한다. 지출 한도는 from으로 늘 UTC 달의 시작을 넘긴다.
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
		// 한 문장으로 읽는다: 나눠 읽으면 그 사이 탈퇴가 끝났을 때 같은 지출을 두 번 더한다
		jdbc.sql("""
				select provider, coalesce(sum(cost_usd), 0) from (
				    select provider, cost_usd from ai_usage where created_at >= :from and provider is not null
				    union all
				    select provider, cost_usd from deleted_user_spend where month >= :month) spent
				group by provider
				""").param("from", Timestamp.from(from)).param("month", YearMonth.from(from.atZone(ZoneOffset.UTC)).atDay(1))
				.query(rs -> { out.put(rs.getString(1), rs.getBigDecimal(2)); });
		return out;
	}
}
