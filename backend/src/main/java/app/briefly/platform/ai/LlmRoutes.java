package app.briefly.platform.ai;

import java.util.Locale;

import app.briefly.platform.ai.ChatLlmClient.Provider;
import app.briefly.platform.config.LlmProperties;
import app.briefly.platform.config.LlmRoutingProperties;
import app.briefly.shared.domain.ai.Stage;

/**
 * 단계별 경로표를 읽는다: 모델 설정표(model_config)의 등급 GVC 줄에 환경 변수 덮어쓰기를 얹는다.
 * BRIEFLY_LLM_ROUTE_<단계>=provider[:model] 은 1순위 제공자(와 모델)를, BRIEFLY_LLM_MODELS_<단계>=model 은 1순위 모델만 바꾼다.
 */
final class LlmRoutes {

	/** 부를 곳 하나. model이 null이면 그 제공자의 기본 모델 */
	record Target(Provider provider, String model) {
	}

	/** @param fallback 예비 (없으면 null) @param overridden 환경 변수로 1순위를 직접 정했는지 */
	record Route(Target primary, Target fallback, boolean overridden) {
	}

	private final ModelConfig models;
	private final LlmProperties llm;
	private final LlmRoutingProperties routing;

	LlmRoutes(ModelConfig models, LlmProperties llm, LlmRoutingProperties routing) {
		this.models = models;
		this.llm = llm;
		this.routing = routing;
	}

	Route of(Stage stage) {
		var row = models.route(stage);
		Target fallback = has(row.fallbackProvider()) ? new Target(provider(row.fallbackProvider()), blankToNull(row.fallbackModel())) : null;
		String override = routing.routeFor(stage.name());
		if (override != null) {
			String[] parts = override.split(":", 2);
			return new Route(new Target(provider(parts[0]), parts.length == 2 ? blankToNull(parts[1]) : null), fallback, true);
		}
		String model = llm.models().entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(stage.name()))
				.map(e -> blankToNull(e.getValue())).filter(m -> m != null).findFirst().orElse(blankToNull(row.model()));
		return new Route(new Target(provider(row.provider()), model), fallback, false);
	}

	/** 단계별 경로에서 쓸 수 있는 제공자 이름만 받는다 */
	static Provider provider(String name) {
		String n = name == null ? "" : name.strip().toUpperCase(Locale.ROOT);
		return switch (n) {
			case "ANTHROPIC", "CLAUDE" -> Provider.ANTHROPIC;
			case "OPENAI" -> Provider.OPENAI;
			case "GPU" -> Provider.GPU;
			default -> throw new IllegalArgumentException("단계별 경로의 제공자 이름을 알 수 없습니다 (anthropic·openai·gpu): " + name);
		};
	}

	private static String blankToNull(String s) {
		return has(s) ? s.strip() : null;
	}

	private static boolean has(String s) {
		return s != null && !s.isBlank();
	}
}
