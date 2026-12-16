package app.adcheck.platform.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import app.adcheck.shared.domain.UserId;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.platform.config.AdcheckProperties;
import app.adcheck.platform.config.GeminiProperties;
import app.adcheck.platform.config.LlmProperties;


/**
 * 단계별 후보 순서와 한도·장애 뒤 잠시 쉬는 시간을 관리한다.
 * 사용자 키로 부른 한도 초과(429)는 그 사용자의 그 키에만 쉬는 시간을 둔다 (다른 사용자의 키는 한도가 따로다).
 * 모델 자체 장애(503 등)와 서비스 키의 한도 초과는 모두가 함께 쓴다.
 */
final class ChatModelCandidates {

	/**
	 * 사용자 키 하나를 가리키는 이름표. 사용자 번호와 키 판(revision)의 지문(SHA-256 앞 8바이트)만 지니고 키·판 자체는 지니지 않는다.
	 * 사용자가 키를 바꾸면 지문이 달라져 예전 키의 쉬는 시간이 남지 않는다.
	 */
	record KeyScope(UserId user, String fingerprint) {
		static KeyScope of(UserId user, String revision) {
			try {
				byte[] digest = MessageDigest.getInstance("SHA-256").digest(String.valueOf(revision).getBytes(StandardCharsets.UTF_8));
				return new KeyScope(user, HexFormat.of().formatHex(Arrays.copyOf(digest, 8)));
			} catch (NoSuchAlgorithmException e) {
				throw new IllegalStateException(e);
			}
		}

		@Override
		public String toString() {
			return "KeyScope[" + user.value() + "]";
		}
	}

	/** 한 사용자의 지금 키에 걸린 모델별 쉬는 시간 */
	private record KeyCooldown(String fingerprint, Map<String, Instant> until) {
		boolean over(Instant now) {
			return until.values().stream().noneMatch(t -> t.isAfter(now));
		}
	}

	private final ChatLlmClient.Provider provider;
	private final ModelConfig models;
	private final AdcheckProperties.Fal fal;
	private final GeminiProperties gemini;
	private final LlmProperties llm;
	private final Clock clock;
	private final Map<String, Instant> cooldownUntil = new ConcurrentHashMap<>();
	/** 사용자마다 하나 (지금 키의 것만). 쉬는 시간이 다 지나면 지운다 */
	private final Map<UserId, KeyCooldown> keyCooldowns = new ConcurrentHashMap<>();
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
		failed(model, kind, null);
	}

	/** @param key 사용자 키로 불렀으면 그 키, 서비스 키면 null */
	void failed(String model, LlmException.Kind kind, KeyScope key) {
		Instant now = clock.instant();
		if (kind == LlmException.Kind.RATE_LIMIT && key != null) {
			keyCooldowns.compute(key.user(), (user, old) -> {
				var until = old == null || !old.fingerprint().equals(key.fingerprint()) ? new HashMap<String, Instant>()
						: new HashMap<>(old.until());
				until.put(model, now.plus(COOLDOWN));
				return new KeyCooldown(key.fingerprint(), Map.copyOf(until));
			});
		} else if (kind == LlmException.Kind.RATE_LIMIT) {
			cooldownUntil.put(model, now.plus(COOLDOWN));
		}
		if (kind == LlmException.Kind.UNAVAILABLE) cooldownUntil.put(model, now.plus(BUSY_COOLDOWN));
		forgetOver(now);
	}

	List<String> candidates(Stage stage) {
		return candidates(stage, null);
	}

	/** @param key 사용자 키로 부르면 그 키, 서비스 키면 null */
	List<String> candidates(Stage stage, KeyScope key) {
		List<String> all = allCandidates(stage);
		var now = clock.instant();
		var mine = key == null ? null : keyCooldowns.get(key.user());
		Map<String, Instant> own = mine != null && mine.fingerprint().equals(key.fingerprint()) ? mine.until() : Map.of();
		List<String> ready = all.stream().filter(m -> !cooldownUntil.getOrDefault(m, now).isAfter(now)
				&& !own.getOrDefault(m, now).isAfter(now)).toList();
		return ready.isEmpty() ? all : ready;
	}

	/** 쉬는 시간을 지니고 있는 사용자 키 수 (시험용) */
	int trackedKeys() {
		return keyCooldowns.size();
	}

	/** 다 지난 쉬는 시간을 지운다: 사용자마다 쌓이는 값이 끝없이 늘지 않게 */
	private void forgetOver(Instant now) {
		keyCooldowns.values().removeIf(c -> c.over(now));
		cooldownUntil.values().removeIf(t -> !t.isAfter(now));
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
