package app.adcheck.platform.ai;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.platform.config.GeminiProperties;
import app.adcheck.platform.config.LlmProperties;


/** 단계별 후보 순서와 한도·장애 뒤 잠시 쉬는 시간을 관리한다. */
final class ChatModelCandidates {
	private final ChatLlmClient.Provider provider;
	private final ModelConfig models;
	private final AdcheckProperties.Fal fal;
	private final GeminiProperties gemini;
	private final LlmProperties llm;
	private final Clock clock;
	private final Map<String, Instant> cooldownUntil = new ConcurrentHashMap<>();
	private static final Duration COOLDOWN = Duration.ofMinutes(15);
	private static final Duration BUSY_COOLDOWN = Duration.ofMinutes(2);

	ChatModelCandidates(ChatLlmClient.Provider provider, ModelConfig models, AdcheckProperties.Fal fal,
			GeminiProperties gemini, LlmProperties llm, Clock clock) {
		this.provider = provider;
		this.models = models;
		this.fal = fal;
		this.gemini = gemini;
		this.llm = llm;
		this.clock = clock;
	}

	void failed(String model, LlmException.Kind kind) {
		if (kind == LlmException.Kind.RATE_LIMIT) cooldownUntil.put(model, clock.instant().plus(COOLDOWN));
		if (kind == LlmException.Kind.UNAVAILABLE) cooldownUntil.put(model, clock.instant().plus(BUSY_COOLDOWN));
	}

	List<String> candidates(Stage stage) {
		List<String> all = allCandidates(stage);
		var now = clock.instant();
		List<String> ready = all.stream().filter(m -> !cooldownUntil.getOrDefault(m, now).isAfter(now)).toList();
		return ready.isEmpty() ? all : ready;
	}

	/** 부를 모델 순서: 정해 둔 모델(단계별 → 전체) 또는 원래 배정, 그다음 예비 모델 */
	private List<String> allCandidates(Stage stage) {
		String main;
		String fallback;
		if (provider == ChatLlmClient.Provider.GEMINI) {
			// 모든 단계 모델을 따로 정하지 않았으면 짧은 단계는 가벼운 모델 먼저, 실패하면 주 모델
			boolean light = stage.light() && llm.allStages() == null && has(gemini.fallbackModel());
			main = light ? gemini.fallbackModel() : gemini.model();
			fallback = light ? gemini.model() : gemini.fallbackModel();
		} else {
			var m = models.get(stage, fal.tier());
			main = m.model();
			fallback = m.fallback();
		}
		if (llm.modelFor(stage.name()) != null) main = llm.modelFor(stage.name());
		if (llm.fallback() != null) fallback = llm.fallback();
		List<String> out = new ArrayList<>();
		out.add(main);
		if (has(fallback) && !fallback.equals(main)) out.add(fallback);
		return out;
	}

	private static boolean has(String s) {
		return s != null && !s.isBlank();
	}
}
