package app.briefly.platform.ai;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import app.briefly.shared.domain.ai.Stage;

/**
 * 모델 설정표 (model_config). 단계·등급별 모델과 예비 모델을 한 곳에서 정한다.
 * 운영자 테이블이라 사용자 조건이 없다.
 */
@Component
public class ModelConfig {

	public record Models(String model, String fallback) {
	}

	private final JdbcClient jdbc;
	private final Map<String, Models> cache = new ConcurrentHashMap<>();

	public ModelConfig(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Models get(Stage stage, String tier) {
		return cache.computeIfAbsent(stage + "/" + tier, k -> jdbc
				.sql("select model, fallback_model from model_config where stage = :stage and tier = :tier")
				.param("stage", stage.name()).param("tier", tier)
				.query((rs, i) -> new Models(rs.getString(1), rs.getString(2)))
				.optional()
				.orElseThrow(() -> new IllegalStateException("모델 설정이 없습니다: " + k)));
	}

	/**
	 * 단계별 경로표의 한 줄 (등급 GVC). 제공자 이름은 ANTHROPIC·OPENAI·GPU, 모델이 비면 그 제공자의 기본 모델.
	 * 예비 제공자가 없으면 fallbackProvider가 null이다.
	 */
	public record Route(String provider, String model, String fallbackProvider, String fallbackModel) {
	}

	public static final String ROUTE_TIER = "GVC";
	private final Map<Stage, Route> routes = new ConcurrentHashMap<>();

	public Route route(Stage stage) {
		return routes.computeIfAbsent(stage, k -> jdbc
				.sql("select provider, model, fallback_provider, fallback_model from model_config where stage = :stage and tier = :tier")
				.param("stage", stage.name()).param("tier", ROUTE_TIER)
				.query((rs, i) -> new Route(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)))
				.optional()
				.orElseThrow(() -> new IllegalStateException("단계별 경로 설정이 없습니다: " + k + "/" + ROUTE_TIER)));
	}

	public void clearCache() {
		routes.clear();
		cache.clear();
	}
}
