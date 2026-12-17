package app.adcheck.platform.ai;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import app.adcheck.platform.ai.ChatLlmClient.Provider;
import app.adcheck.platform.ai.ChatLlmClient.UserAttempt;
import app.adcheck.platform.ai.LlmRoutes.Target;
import app.adcheck.platform.config.AnthropicProperties;
import app.adcheck.platform.config.GpuProperties;
import app.adcheck.platform.config.LlmProperties;
import app.adcheck.platform.config.LlmRoutingProperties;
import app.adcheck.platform.config.OpenAiProperties;
import app.adcheck.platform.config.ProductionSettings;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;

/**
 * 단계마다 다른 제공자를 부르는 경로 (docs/ai-routing.md). LLM_PROVIDER=routed일 때만 켜진다.
 *
 * <ol>
 * <li>사용자가 자기 OpenRouter 키를 연결했으면 그 경로가 먼저다 (ChatLlmClient의 기존 동작 그대로)</li>
 * <li>경로표(model_config 등급 GVC + 환경 변수)에서 1순위와 예비를 읽는다</li>
 * <li>사실 뽑기(FACTS·MATERIALS)는 사진이 없으면 자체 GPU를 먼저 부른다</li>
 * <li>1순위의 지출이 한도의 80%를 넘으면 양 많은 단계는 자체 GPU를 먼저, 100%면 그 제공자를 건너뛴다</li>
 * <li>설정 안 된 제공자, 사진이 있는데 이미지를 못 받는 제공자는 부르지 않고 건너뛴다</li>
 * <li>부른 곳이 실패하면 다음 제공자로 한 번 넘긴다. 한도(15분)·장애(2분)에 걸린 제공자는 그동안 뒤로 미룬다</li>
 * </ol>
 * 실패한 시도는 사용량 줄(토큰 0, 청구 금액, 모델 "failed:모델", 부른 제공자)로 남긴다: 예비가 답하면 LlmResult.failed에,
 * 끝내 실패하면 LlmException.usages에 담는다. 사용자 키 경로가 실패한 줄(provider OPENROUTER)도 앞에 붙인다.
 * 청구 금액은 줄이 기록되면 ProviderSpend 합으로 지출 한도에 든다 (따로 세지 않으므로 두 번 들지 않고, 서버를 다시 띄워도 남는다).
 */
@Component
@ConditionalOnProperty(name = "adcheck.llm.provider", havingValue = "routed")
public class LlmRouter implements LlmClient {
	private static final Logger log = LoggerFactory.getLogger(LlmRouter.class);
	private static final Duration COOLDOWN = Duration.ofMinutes(15);
	private static final Duration BUSY_COOLDOWN = Duration.ofMinutes(2);
	/** 한 호출에서 실제로 부르는 제공자 수 (1순위 + 예비 한 번) */
	private static final int MAX_ATTEMPTS = 2;

	private final Function<LlmCall, UserAttempt> userPath;
	private final LlmRoutes routes;
	private final Map<Provider, RoutedProvider> providers;
	private final ProviderBudget budget;
	private final Clock clock;
	private final Map<Provider, Instant> restUntil = new ConcurrentHashMap<>();
	private final Set<String> told = ConcurrentHashMap.newKeySet();

	@Autowired
	public LlmRouter(RestClient.Builder builder, ModelConfig models, ChatLlmClient chat, AnthropicProperties anthropic,
			OpenAiProperties openAi, GpuProperties gpu, LlmProperties llm, LlmRoutingProperties routing, ProviderSpend spend,
			@Value("${adcheck.env:}") String mode) {
		this(chat::viaUserKey, new LlmRoutes(models, llm, routing), providers(builder, anthropic, openAi, gpu, new ModelPrices(routing.prices())),
				new ProviderBudget(routing, spend, Clock.systemUTC()), Clock.systemUTC());
		describe();
		// 경로표(DB)를 읽은 뒤라 서버가 요청을 받기 전에 멈출 수 있다 (웹 서버는 빈을 다 만든 뒤에 뜬다)
		requireReachable(mode);
	}

	/**
	 * 운영(ADCHECK_ENV=production)이면 꼭 필요한 단계마다 부를 수 있는 제공자가 있어야 시작한다.
	 * 개발에서는 시작 로그(describe)의 "설정 안 됨" 경고만 남긴다.
	 */
	void requireReachable(String mode) {
		if (!ProductionSettings.isProduction(mode)) return;
		var missing = unreachableStages();
		if (missing.isEmpty()) return;
		throw new IllegalStateException("운영 설정: 부를 수 있는 AI 제공자가 없는 단계가 있어 서버를 시작하지 않습니다 "
				+ "(경로표 model_config 등급 GVC, 단계별 덮어쓰기 ADCHECK_LLM_ROUTE_<단계>, docs/deploy.md):\n - " + String.join("\n - ", missing));
	}

	/**
	 * 부를 곳이 없는 단계: "단계: 이유(빠진 환경 변수 이름)". 1순위와 예비 중 설정된 제공자가 있어야 하고,
	 * 글만 있는 사실 뽑기는 자체 GPU도 받는다. 사진을 보는 단계는 사진을 받는 제공자가 있어야 한다.
	 * 실패해도 기본 틀로 넘어가는 단계(카드 디자인)는 막지 않고 경고만 남긴다.
	 */
	List<String> unreachableStages() {
		var out = new ArrayList<String>();
		for (Stage stage : Stage.values()) {
			if (!stage.called()) continue;
			var route = routes.of(stage);
			var targets = new ArrayList<Target>(List.of(route.primary()));
			if (route.fallback() != null) targets.add(route.fallback());
			var ready = targets.stream().map(t -> providers.get(t.provider())).filter(RoutedProvider::configured).toList();
			boolean gpuTakesText = stage.extraction() && !route.overridden() && providers.get(Provider.GPU).configured();
			String why = ready.isEmpty() && !gpuTakesText
					? "설정된 제공자가 없습니다 (" + String.join(", ", targets.stream().map(t -> t.provider().label() + " "
							+ providers.get(t.provider()).missing()).toList()) + ")"
					: stage.seesPhotos() && ready.stream().noneMatch(RoutedProvider::images)
							? "사진을 받는 제공자가 없습니다 (" + String.join(", ", targets.stream().map(t -> t.provider().label()).toList()) + ")"
							: null;
			if (why == null) continue;
			if (stage.fallsBackWithoutAi()) log.warn("AI 경로 {}: {} → 이 단계는 기본 틀로 넘어갑니다", stage, why);
			else out.add(stage + ": " + why);
		}
		return out;
	}

	LlmRouter(Function<LlmCall, UserAttempt> userPath, LlmRoutes routes, Map<Provider, RoutedProvider> providers,
			ProviderBudget budget, Clock clock) {
		this.userPath = userPath;
		this.routes = routes;
		this.providers = providers;
		this.budget = budget;
		this.clock = clock;
	}

	private static Map<Provider, RoutedProvider> providers(RestClient.Builder builder, AnthropicProperties anthropic,
			OpenAiProperties openAi, GpuProperties gpu, ModelPrices prices) {
		var out = new EnumMap<Provider, RoutedProvider>(Provider.class);
		out.put(Provider.ANTHROPIC, new AnthropicLlmClient(anthropic, prices));
		out.put(Provider.OPENAI, ChatRoutedProvider.openAi(builder, openAi, prices));
		out.put(Provider.GPU, ChatRoutedProvider.gpu(builder, gpu, prices));
		return out;
	}

	/** 부를 수 있는 제공자가 하나라도 있는지 */
	public boolean configured() {
		return providers.values().stream().anyMatch(RoutedProvider::configured);
	}

	@Override
	public LlmResult complete(LlmCall call) {
		var own = userPath.apply(call);
		if (own.answer() != null) return own.answer();

		boolean budgetStop = false;
		var usable = new ArrayList<Target>();
		for (Target target : chain(call)) {
			RoutedProvider provider = providers.get(target.provider());
			String why = !provider.configured() ? "설정 안 됨(" + provider.missing() + ")"
					: !call.images().isEmpty() && !provider.images() ? "이미지 미지원"
					: budget.level(target.provider()) == ProviderBudget.Level.EXHAUSTED ? "월 지출 한도 소진" : null;
			if (why == null) {
				usable.add(target);
				continue;
			}
			budgetStop |= why.startsWith("월");
			if (told.add(call.stage() + "/" + target.provider() + "/" + why)) {
				log.warn("AI 경로 stage={} {} 건너뜀: {}", call.stage(), target.provider().label(), why);
			}
		}
		if (usable.isEmpty()) {
			// 서비스 제공자는 아무 곳도 부르지 않았으므로 줄이 없다 (사용자 키가 실패했으면 그 줄만)
			throw new LlmException(budgetStop ? LlmException.Kind.INSUFFICIENT_CREDIT : LlmException.Kind.AUTH,
					"부를 수 있는 AI 제공자가 없습니다 (단계 " + call.stage() + ")").withUsages(own.failed());
		}
		Instant now = clock.instant();
		var ready = usable.stream().filter(t -> !restUntil.getOrDefault(t.provider(), now).isAfter(now)).toList();
		var order = ready.isEmpty() ? usable : ready;
		LlmException last = null;
		var failed = new ArrayList<LlmUsage>(own.failed());
		for (Target target : order.subList(0, Math.min(MAX_ATTEMPTS, order.size()))) {
			RoutedProvider provider = providers.get(target.provider());
			String model = target.model() != null ? target.model() : provider.defaultModel();
			long started = System.nanoTime();
			try {
				LlmResult result = provider.complete(call, model);
				return result.after(failed);
			} catch (LlmException e) {
				last = e;
				// 실패한 시도도 사용량 줄로 남긴다. 청구 금액은 그 줄이 기록되면 ProviderSpend 합으로 지출 한도에 든다
				failed.add(e.usage(call.stage(), model, target.provider().name(), (System.nanoTime() - started) / 1_000_000));
				rest(target.provider(), e.kind());
				log.warn("AI 경로 stage={} {} model={} 실패({}: {}), 다음 제공자로", call.stage(), target.provider().label(), model,
						e.kind(), e.getMessage());
			}
		}
		throw last.withUsages(failed);
	}

	/** 이 호출에서 부를 순서 (같은 제공자는 한 번만) */
	private List<Target> chain(LlmCall call) {
		var route = routes.of(call.stage());
		var gpu = new Target(Provider.GPU, null);
		var out = new ArrayList<Target>();
		Provider first = route.primary().provider();
		if (call.stage().bulk() && first != Provider.GPU && budget.level(first) != ProviderBudget.Level.OK) out.add(gpu);
		if (call.stage().extraction() && call.images().isEmpty() && !route.overridden()) {
			out.add(gpu);
			if (route.fallback() != null) out.add(route.fallback());
			out.add(route.primary());
		} else {
			out.add(route.primary());
			if (route.fallback() != null) out.add(route.fallback());
		}
		var seen = new ArrayList<Provider>();
		return out.stream().filter(t -> !seen.contains(t.provider()) && seen.add(t.provider())).toList();
	}

	private void rest(Provider provider, LlmException.Kind kind) {
		Duration time = switch (kind) {
			case RATE_LIMIT, INSUFFICIENT_CREDIT, AUTH -> COOLDOWN;
			case UNAVAILABLE -> BUSY_COOLDOWN;
			case BAD_RESPONSE, REFUSED -> null;
		};
		if (time != null) restUntil.put(provider, clock.instant().plus(time));
	}

	/** 시작 로그: 제공자별 설정 상태·한도와 단계별 경로 */
	private void describe() {
		providers.forEach((name, provider) -> {
			var limit = budget.limit(name);
			if (provider.configured()) {
				log.info("AI 경로 제공자 {}: 기본 모델 {} · 이미지 {} · 월 한도 {}", name.label(), provider.defaultModel(),
						provider.images() ? "지원" : "미지원", limit == null ? "없음" : "$" + limit);
			} else {
				log.warn("AI 경로 제공자 {}: 설정 안 됨 ({} 없음) → 이 제공자가 맡은 단계는 건너뛰고 예비로 넘깁니다", name.label(), provider.missing());
			}
			budget.level(name);
		});
		for (Stage stage : Stage.values()) {
			var route = routes.of(stage);
			log.info("AI 경로 {}: {}{}{}", stage, text(route.primary()), route.fallback() == null ? "" : " → 예비 " + text(route.fallback()),
					route.overridden() ? " (환경 변수로 지정)" : stage.extraction() ? " (사진 없이 글만 있으면 자체 GPU 먼저)" : "");
		}
	}

	private String text(Target target) {
		String model = target.model() != null ? target.model() : providers.get(target.provider()).defaultModel();
		return target.provider().label() + "(" + (model == null ? "모델 미정" : model) + ")";
	}
}
