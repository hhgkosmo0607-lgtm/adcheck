package app.adcheck.platform.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import app.adcheck.platform.ai.ChatLlmClient.Provider;
import app.adcheck.platform.config.LlmProperties;
import app.adcheck.platform.config.LlmRoutingProperties;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.Stage;

/**
 * 단계별 경로: 제공자 고르기, 사진 유무 갈림, 건너뛰기, 예비 전환, 쉬기, 덮어쓰기, 지출 한도.
 * 제공자는 모두 가짜다 (실제 AI를 부르지 않는다). 경로표는 V31__ai_routing.sql과 같은 배정.
 */
class LlmRouterTest {

	/** 부른 기록을 남기는 가짜 제공자 */
	static class Fake implements RoutedProvider {
		final Provider name;
		boolean configured = true;
		boolean images;
		LlmException.Kind fails;
		/** 실패해도 나간 요금 (거절·잘림) */
		BigDecimal billed;
		final List<String> calls;

		Fake(Provider name, boolean images, List<String> calls) {
			this.name = name;
			this.images = images;
			this.calls = calls;
		}

		@Override public boolean configured() { return configured; }
		@Override public String missing() { return configured ? null : name + "_MODEL"; }
		@Override public String defaultModel() { return name.name().toLowerCase() + "-default"; }
		@Override public boolean images() { return images; }

		@Override
		public LlmResult complete(LlmCall call, String model) {
			calls.add(name + ":" + model);
			if (fails != null) throw new LlmException(fails, "시험용 실패", billed);
			return new LlmResult("{}", new LlmUsage(call.stage(), model, 1, 1, 0, BigDecimal.ZERO, 1, name.name(), null));
		}
	}

	/** DB 없이 V31의 등급 GVC 줄과 같은 경로표 */
	static class GvcRoutes extends ModelConfig {
		GvcRoutes() {
			super(null);
		}

		@Override
		public Route route(Stage stage) {
			return switch (stage) {
				case PLAN, COPY -> new Route("ANTHROPIC", "", "OPENAI", null);
				case REVIEW -> new Route("OPENAI", "", "GPU", null);
				case PHOTO, PHOTO_KIND, FACTS, MATERIALS -> new Route("OPENAI", "", "ANTHROPIC", "claude-haiku-5-5");
				case SPECS, REVIEWS, BRIEF -> new Route("GPU", "", "OPENAI", null);
				case DESIGN -> new Route("GPU", "", "ANTHROPIC", null);
			};
		}
	}

	static class MovingClock extends Clock {
		Instant now = Instant.parse("2026-11-15T03:00:00Z");
		@Override public ZoneId getZone() { return ZoneId.of("UTC"); }
		@Override public Clock withZone(ZoneId zone) { return this; }
		@Override public Instant instant() { return now; }
	}

	final List<String> calls = new ArrayList<>();
	final Fake claude = new Fake(Provider.ANTHROPIC, true, calls);
	final Fake openAi = new Fake(Provider.OPENAI, true, calls);
	final Fake gpu = new Fake(Provider.GPU, false, calls);
	final MovingClock clock = new MovingClock();
	final Map<String, BigDecimal> spent = new HashMap<>();
	int spendReads;
	LlmResult userAnswer;
	/** 사용자 키 경로가 실패한 시도들 (서비스로 넘어간 경우) */
	List<LlmUsage> userFailed = List.of();

	LlmRouter router() {
		return router(LlmRoutingProperties.none(), Map.of());
	}

	LlmRouter router(LlmRoutingProperties routing, Map<String, String> stageModels) {
		var providers = new EnumMap<Provider, RoutedProvider>(Provider.class);
		providers.put(Provider.ANTHROPIC, claude);
		providers.put(Provider.OPENAI, openAi);
		providers.put(Provider.GPU, gpu);
		var routes = new LlmRoutes(new GvcRoutes(), new LlmProperties("routed", null, null, stageModels), routing);
		var budget = new ProviderBudget(routing, from -> {
			spendReads++;
			assertThat(from).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
			return spent;
		}, clock);
		return new LlmRouter(call -> new ChatLlmClient.UserAttempt(userAnswer, userAnswer == null ? userFailed : List.of()), routes, providers, budget, clock);
	}

	static LlmCall text(Stage stage) {
		return LlmCall.json(stage, "지시문", "내용");
	}

	static LlmCall withPhoto(Stage stage) {
		return new LlmCall(stage, "지시문", "내용", true, 0.2, List.of(new LlmImage(new byte[] {1}, "image/jpeg")));
	}

	@Test
	void eachStageGoesToItsOwnProvider() {
		var router = router();
		for (Stage stage : List.of(Stage.PLAN, Stage.COPY, Stage.REVIEW, Stage.SPECS, Stage.REVIEWS, Stage.BRIEF, Stage.DESIGN)) {
			router.complete(text(stage));
		}
		router.complete(withPhoto(Stage.PHOTO));
		router.complete(withPhoto(Stage.PHOTO_KIND));
		// Claude는 쓰기, OpenAI는 보기와 검사, 자체 GPU는 뽑기와 코드. 모델 칸이 비면 제공자의 기본 모델
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "ANTHROPIC:anthropic-default", "OPENAI:openai-default",
				"GPU:gpu-default", "GPU:gpu-default", "GPU:gpu-default", "GPU:gpu-default", "OPENAI:openai-default", "OPENAI:openai-default");
	}

	@ParameterizedTest
	@EnumSource(value = Stage.class, names = { "FACTS", "MATERIALS" })
	void factFindingSplitsOnWhetherThereArePhotos(Stage stage) {
		var router = router();
		router.complete(text(stage));
		router.complete(withPhoto(stage));
		// 글만 있으면 자체 GPU, 사진이 있으면 이미지가 되는 OpenAI
		assertThat(calls).containsExactly("GPU:gpu-default", "OPENAI:openai-default");
	}

	@Test
	void callsWithPhotosNeverGoToAProviderWithoutImageSupport() {
		var router = router();
		// DESIGN의 1순위는 자체 GPU지만 사진이 있으면 예비(Claude)로 간다
		router.complete(withPhoto(Stage.DESIGN));
		// 이미지가 되는 곳이 모두 실패해도 자체 GPU로는 보내지 않는다
		openAi.fails = LlmException.Kind.UNAVAILABLE;
		claude.fails = LlmException.Kind.UNAVAILABLE;
		assertThatThrownBy(() -> router.complete(withPhoto(Stage.FACTS))).isInstanceOf(LlmException.class);
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "OPENAI:openai-default", "ANTHROPIC:claude-haiku-5-5");
		assertThat(calls).noneMatch(c -> c.startsWith("GPU"));
		// 자체 GPU가 이미지를 받게 설정되면 그때는 보낸다
		gpu.images = true;
		calls.clear();
		router.complete(withPhoto(Stage.DESIGN));
		assertThat(calls).containsExactly("GPU:gpu-default");
	}

	@Test
	void providerThatIsNotConfiguredIsSkippedWithoutACall() {
		// OpenAI·자체 GPU의 모델 이름을 아직 모르는 처음 상태
		openAi.configured = false;
		gpu.configured = false;
		var router = router();
		router.complete(text(Stage.PLAN));
		router.complete(text(Stage.FACTS));
		router.complete(withPhoto(Stage.PHOTO));
		router.complete(text(Stage.DESIGN));
		// 1순위든 예비든 Claude가 있는 단계는 모두 Claude로 간다 (둘 다 없는 단계는 아래 테스트)
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "ANTHROPIC:claude-haiku-5-5", "ANTHROPIC:claude-haiku-5-5",
				"ANTHROPIC:anthropic-default");
		assertThat(router.configured()).isTrue();
	}

	@Test
	void whenNoProviderCanBeCalledItFailsClearly() {
		openAi.configured = false;
		gpu.configured = false;
		assertThatThrownBy(() -> router().complete(text(Stage.BRIEF))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).kind()).isEqualTo(LlmException.Kind.AUTH))
				.hasMessageContaining("BRIEF");
		assertThatThrownBy(() -> router().complete(text(Stage.REVIEW))).isInstanceOf(LlmException.class);
		assertThat(calls).isEmpty();
		claude.configured = false;
		assertThat(router().configured()).isFalse();
	}

	@ParameterizedTest
	@EnumSource(LlmException.Kind.class)
	void anyFailureOfTheFirstProviderMovesToTheFallbackOnce(LlmException.Kind kind) {
		claude.fails = kind;
		var result = router().complete(text(Stage.COPY));
		assertThat(result.usage().provider()).isEqualTo("OPENAI");
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "OPENAI:openai-default");
	}

	@Test
	void whenTheFallbackAlsoFailsItStopsAfterTwoProviders() {
		gpu.fails = LlmException.Kind.UNAVAILABLE;
		claude.fails = LlmException.Kind.REFUSED;
		openAi.fails = LlmException.Kind.RATE_LIMIT;
		// 글만 있는 FACTS: 자체 GPU → 예비 Claude. 세 번째(OpenAI)까지는 가지 않는다
		assertThatThrownBy(() -> router().complete(text(Stage.FACTS))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).kind()).isEqualTo(LlmException.Kind.REFUSED));
		assertThat(calls).containsExactly("GPU:gpu-default", "ANTHROPIC:claude-haiku-5-5");
	}

	@Test
	void rateLimitedProviderRestsFifteenMinutesAndBusyOneTwoMinutes() {
		var router = router();
		claude.fails = LlmException.Kind.RATE_LIMIT;
		router.complete(text(Stage.PLAN));
		claude.fails = null;
		router.complete(text(Stage.COPY));
		clock.now = clock.now.plus(Duration.ofMinutes(14));
		router.complete(text(Stage.PLAN));
		clock.now = clock.now.plus(Duration.ofMinutes(2));
		router.complete(text(Stage.PLAN));
		// 한도에 걸린 Claude는 15분 동안 건너뛰고(다른 단계도) 그 뒤 다시 1순위
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "OPENAI:openai-default", "OPENAI:openai-default",
				"OPENAI:openai-default", "ANTHROPIC:anthropic-default");

		calls.clear();
		gpu.fails = LlmException.Kind.UNAVAILABLE;
		router.complete(text(Stage.BRIEF));
		gpu.fails = null;
		router.complete(text(Stage.SPECS));
		clock.now = clock.now.plus(Duration.ofMinutes(3));
		router.complete(text(Stage.SPECS));
		assertThat(calls).containsExactly("GPU:gpu-default", "OPENAI:openai-default", "OPENAI:openai-default", "GPU:gpu-default");
	}

	@Test
	void refusalAndBadAnswerDoNotPutTheProviderToRest() {
		var router = router();
		claude.fails = LlmException.Kind.REFUSED;
		router.complete(text(Stage.COPY));
		claude.fails = null;
		router.complete(text(Stage.COPY));
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "OPENAI:openai-default", "ANTHROPIC:anthropic-default");
	}

	@Test
	void whenEveryProviderIsRestingItStillTries() {
		var router = router();
		claude.fails = LlmException.Kind.RATE_LIMIT;
		openAi.fails = LlmException.Kind.RATE_LIMIT;
		assertThatThrownBy(() -> router.complete(text(Stage.PLAN))).isInstanceOf(LlmException.class);
		claude.fails = null;
		router.complete(text(Stage.PLAN));
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "OPENAI:openai-default", "ANTHROPIC:anthropic-default");
	}

	@Test
	void environmentOverridesPickProviderAndModelPerStage() {
		var routing = new LlmRoutingProperties(Map.of("copy", "openai:gpt-test", "FACTS", "anthropic", "brief", " Claude : claude-haiku-5-5 "),
				null, null);
		var router = router(routing, Map.of("PLAN", "claude-sonnet-5-5"));
		router.complete(text(Stage.COPY));
		// 1순위를 직접 정한 단계는 "글만 있으면 자체 GPU 먼저" 규칙을 쓰지 않는다
		router.complete(text(Stage.FACTS));
		router.complete(text(Stage.BRIEF));
		// ADCHECK_LLM_MODELS_<단계>는 1순위의 모델만 바꾼다
		router.complete(text(Stage.PLAN));
		router.complete(text(Stage.REVIEW));
		assertThat(calls).containsExactly("OPENAI:gpt-test", "ANTHROPIC:anthropic-default", "ANTHROPIC:claude-haiku-5-5",
				"ANTHROPIC:claude-sonnet-5-5", "OPENAI:openai-default");
		assertThatThrownBy(() -> router(new LlmRoutingProperties(Map.of("PLAN", "gemini"), null, null), Map.of()).complete(text(Stage.PLAN)))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("gemini");
	}

	@Test
	void atEightyPercentOfTheBudgetBulkStagesGoToTheGpuFirst() {
		var routing = new LlmRoutingProperties(Map.of("DESIGN", "anthropic"), Map.of("anthropic", new BigDecimal("100"), "OPENAI", new BigDecimal("50")), null);
		var router = router(routing, Map.of());
		spent.put("ANTHROPIC", new BigDecimal("79.99"));
		spent.put("OPENAI", new BigDecimal("10"));
		router.complete(text(Stage.DESIGN));
		// 1분 뒤 다시 읽으면 80%를 넘어 있다
		spent.put("ANTHROPIC", new BigDecimal("80"));
		spent.put("OPENAI", new BigDecimal("45"));
		router.complete(text(Stage.DESIGN));
		clock.now = clock.now.plus(Duration.ofSeconds(61));
		router.complete(text(Stage.DESIGN));
		// 쓰기 단계는 80%를 넘어도 그대로 Claude
		router.complete(text(Stage.PLAN));
		// OpenAI가 1순위인 뽑기: 사진이 있어도 자체 GPU가 이미지를 못 받으면 OpenAI로 간다
		router.complete(withPhoto(Stage.FACTS));
		gpu.images = true;
		router.complete(withPhoto(Stage.FACTS));
		// 양 많은 단계가 아닌 사진 고르기는 그대로 OpenAI
		router.complete(withPhoto(Stage.PHOTO));
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default", "ANTHROPIC:anthropic-default", "GPU:gpu-default",
				"ANTHROPIC:anthropic-default", "OPENAI:openai-default", "GPU:gpu-default", "OPENAI:openai-default");
		// 지출 합은 잠깐 기억해 두고 다시 읽는다 (호출마다 DB를 읽지 않는다)
		assertThat(spendReads).isEqualTo(2);
	}

	@Test
	void atTheFullBudgetTheProviderIsSkippedForItsFallback() {
		var routing = new LlmRoutingProperties(null, Map.of("anthropic", new BigDecimal("100")), null);
		var router = router(routing, Map.of());
		spent.put("ANTHROPIC", new BigDecimal("100.00"));
		router.complete(text(Stage.PLAN));
		router.complete(text(Stage.COPY));
		// 예비가 Claude인 단계도 Claude를 건너뛴다: 1순위(자체 GPU)가 실패하면 넘길 곳이 없다
		gpu.fails = LlmException.Kind.UNAVAILABLE;
		assertThatThrownBy(() -> router.complete(text(Stage.DESIGN))).isInstanceOf(LlmException.class);
		assertThat(calls).containsExactly("OPENAI:openai-default", "OPENAI:openai-default", "GPU:gpu-default");
		// 쓸 수 있는 곳이 한도 때문에 하나도 없으면 잔액 부족으로 알린다
		openAi.configured = false;
		assertThatThrownBy(() -> router.complete(text(Stage.PLAN))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).kind()).isEqualTo(LlmException.Kind.INSUFFICIENT_CREDIT));
	}

	@Test
	void withoutABudgetSettingSpendIsNeverRead() {
		spent.put("ANTHROPIC", new BigDecimal("99999"));
		router().complete(text(Stage.PLAN));
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default");
		assertThat(spendReads).isZero();
	}

	@Test
	void callerWithTheirOwnOpenRouterKeyKeepsTheExistingPath() {
		userAnswer = new LlmResult("사용자 키 답", new LlmUsage(Stage.COPY, "google/COPY", 1, 1, BigDecimal.ONE, 1));
		assertThat(router().complete(text(Stage.COPY)).text()).isEqualTo("사용자 키 답");
		assertThat(calls).isEmpty();
	}

	@Test
	void failedFirstAttemptTravelsWithTheFallbackAnswer() {
		claude.fails = LlmException.Kind.REFUSED;
		claude.billed = new BigDecimal("0.03");
		var result = router().complete(text(Stage.COPY));
		assertThat(result.failed()).singleElement().satisfies(u -> {
			assertThat(u.stage()).isEqualTo(Stage.COPY);
			assertThat(u.model()).isEqualTo("failed:anthropic-default");
			assertThat(u.promptTokens()).isZero();
			assertThat(u.completionTokens()).isZero();
			assertThat(u.costUsd()).isEqualByComparingTo("0.03");
			// 부른 제공자를 남긴다. 기록되면 지출 합(ProviderSpend)에 든다
			assertThat(u.provider()).isEqualTo("ANTHROPIC");
		});
		assertThat(result.usages()).extracting(LlmUsage::model).containsExactly("failed:anthropic-default", "openai-default");
	}

	@Test
	void successOnTheFirstTryCarriesNoFailedRows() {
		var result = router().complete(text(Stage.COPY));
		assertThat(result.failed()).isEmpty();
		assertThat(result.usages()).containsExactly(result.usage());
	}

	@Test
	void whenEveryAttemptFailsTheExceptionCarriesARowPerAttempt() {
		gpu.fails = LlmException.Kind.UNAVAILABLE;
		claude.fails = LlmException.Kind.REFUSED;
		claude.billed = new BigDecimal("0.02");
		var router = router();
		assertThatThrownBy(() -> router.completeRecorded(text(Stage.FACTS))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).usages()).satisfiesExactly(
						u -> {
							assertThat(u.model()).isEqualTo("failed:gpu-default");
							assertThat(u.costUsd()).isNull();
							assertThat(u.provider()).isEqualTo("GPU");
						},
						u -> {
							assertThat(u.model()).isEqualTo("failed:claude-haiku-5-5");
							assertThat(u.costUsd()).isEqualByComparingTo("0.02");
							assertThat(u.provider()).isEqualTo("ANTHROPIC");
						}));
	}

	@Test
	void whenNothingWasCalledThereIsNoUsageRow() {
		openAi.configured = false;
		gpu.configured = false;
		assertThatThrownBy(() -> router().completeRecorded(text(Stage.BRIEF))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).usages()).isEmpty());
	}

	/** 호출부가 줄을 기록한 것처럼 ProviderSpend의 규칙(provider가 있는 줄만, 제공자별 합)으로 지출 합에 더한다 */
	void record(List<LlmUsage> rows) {
		for (LlmUsage u : rows) {
			if (u.provider() != null && u.costUsd() != null) spent.merge(u.provider(), u.costUsd(), BigDecimal::add);
		}
	}

	@Test
	void failedAttemptCostIsCountedOnceTowardTheBudget() {
		var routing = new LlmRoutingProperties(null, Map.of("anthropic", new BigDecimal("1.00")), null);
		var router = router(routing, Map.of());
		claude.fails = LlmException.Kind.REFUSED;
		claude.billed = new BigDecimal("0.60");
		record(router.complete(text(Stage.COPY)).usages());
		assertThat(spent.get("ANTHROPIC")).isEqualByComparingTo("0.60");
		clock.now = clock.now.plus(Duration.ofMinutes(2));
		claude.fails = null;
		calls.clear();
		// 두 번 셌다면 $1.20으로 한도를 넘어 Claude를 건너뛴다. 한 번만 세면 $0.60이라 그대로 Claude가 1순위
		router.complete(text(Stage.COPY));
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default");
	}

	@Test
	void failedAttemptSpendSurvivesARestartBecauseItIsReadFromTheRecords() {
		var routing = new LlmRoutingProperties(null, Map.of("anthropic", new BigDecimal("1.00")), null);
		claude.fails = LlmException.Kind.REFUSED;
		claude.billed = new BigDecimal("1.00");
		record(router(routing, Map.of()).complete(text(Stage.COPY)).usages());
		claude.fails = null;
		calls.clear();
		// 다시 띄운 서버(새 라우터·새 한도 계산)도 기록에서 합을 읽으므로 한도를 다 쓴 Claude를 건너뛴다
		router(routing, Map.of()).complete(text(Stage.COPY));
		assertThat(calls).containsExactly("OPENAI:openai-default");
	}

	@Test
	void failedUserKeyAttemptComesFirstAndDoesNotCountAgainstTheServiceBudget() {
		var routing = new LlmRoutingProperties(null, Map.of("anthropic", new BigDecimal("1.00")), null);
		var router = router(routing, Map.of());
		userFailed = List.of(new LlmUsage(Stage.COPY, "failed:google/COPY", 0, 0, 0, new BigDecimal("5.00"), 1, "OPENROUTER", null));
		var result = router.complete(text(Stage.COPY));
		assertThat(result.usages()).extracting(LlmUsage::model).containsExactly("failed:google/COPY", "anthropic-default");
		record(result.usages());
		clock.now = clock.now.plus(Duration.ofMinutes(2));
		calls.clear();
		// 사용자 키의 $5는 OPENROUTER 몫이라 Claude 한도($1)에 들지 않는다
		router.complete(text(Stage.COPY));
		assertThat(calls).containsExactly("ANTHROPIC:anthropic-default");
	}

	@Test
	void failedUserKeyAttemptStaysOnTheExceptionWhenNoServiceProviderCanBeCalled() {
		openAi.configured = false;
		gpu.configured = false;
		userFailed = List.of(new LlmUsage(Stage.BRIEF, "failed:google/BRIEF", 0, 0, 0, null, 1, "OPENROUTER", null));
		assertThatThrownBy(() -> router().completeRecorded(text(Stage.BRIEF))).isInstanceOf(LlmException.class)
				.satisfies(e -> assertThat(((LlmException) e).usages()).extracting(LlmUsage::model).containsExactly("failed:google/BRIEF"));
	}


	// --- 운영 시작 검사: 단계마다 부를 수 있는 제공자가 있는지 (V31 배정표 기준) ---

	@Test
	void gpuAloneLeavesWritingAndPhotoStagesWithNobodyToCall() {
		claude.configured = false;
		openAi.configured = false;
		var unreachable = router().unreachableStages();
		assertThat(unreachable).anySatisfy(s -> assertThat(s).startsWith("PLAN:"))
				.anySatisfy(s -> assertThat(s).startsWith("COPY:"))
				.anySatisfy(s -> assertThat(s).startsWith("PHOTO:"))
				.anySatisfy(s -> assertThat(s).startsWith("PHOTO_KIND:"))
				// 글만 있는 사실 뽑기는 GPU가 먼저 받지만, 사진이 오면 받을 곳이 없다
				.anySatisfy(s -> assertThat(s).startsWith("FACTS:"))
				.noneSatisfy(s -> assertThat(s).startsWith("SPECS:"))
				.noneSatisfy(s -> assertThat(s).startsWith("BRIEF:"))
				// 카드 디자인은 실패하면 기본 틀로 그리므로 시작을 막지 않는다
				.noneSatisfy(s -> assertThat(s).startsWith("DESIGN:"));
		assertThatThrownBy(() -> router().requireReachable("production"))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("PLAN").hasMessageContaining("ANTHROPIC_MODEL")
				.hasNoCause();
	}

	@Test
	void everyStageReachableWhenTheAssignedProvidersAreSet() {
		assertThat(router().unreachableStages()).isEmpty();
		router().requireReachable("production");
	}

	@Test
	void photoStagesNeedAProviderThatTakesImages() {
		claude.configured = false;
		openAi.images = false;
		assertThat(router().unreachableStages()).anySatisfy(s -> assertThat(s).startsWith("PHOTO:").contains("사진"));
	}

	/** MATERIALS는 비용 기록에만 쓰는 이름이고 실제 호출은 FACTS로 간다. 그 경로에 부를 곳이 없어도 시작을 막지 않는다 */
	@Test
	void costOnlyStageIsNotRequired() {
		claude.configured = false;
		gpu.configured = false;
		var routing = new LlmRoutingProperties(Map.of("MATERIALS", "gpu"), null, null);
		assertThat(router(routing, Map.of()).unreachableStages()).isEmpty();
	}

	@Test
	void developmentDoesNotStopOnMissingStages() {
		claude.configured = false;
		openAi.configured = false;
		router().requireReachable("");
		router().requireReachable(null);
	}
}
