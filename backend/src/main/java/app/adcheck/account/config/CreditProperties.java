package app.adcheck.account.config;

import java.time.ZoneId;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import app.adcheck.account.domain.Plan;

/**
 * 결과물 제작 크레딧 (adcheck.credits).
 *
 * @param monthly 요금제마다 한 달에 만들 수 있는 결과물 수. 요금이 정해지기 전까지의 자리 값이다 (application.yml)
 * @param zone    달을 셀 시간대
 */
@ConfigurationProperties("adcheck.credits")
public record CreditProperties(Map<Plan, Integer> monthly, @DefaultValue("Asia/Seoul") ZoneId zone) {

	public CreditProperties {
		monthly = monthly == null ? Map.of() : Map.copyOf(monthly);
	}
}
