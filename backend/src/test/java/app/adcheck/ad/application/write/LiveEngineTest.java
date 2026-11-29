package app.adcheck.ad.application.write;

import app.adcheck.support.Samples;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.domain.Brief;
import app.adcheck.ad.domain.Goal;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.check.ComplianceRules;
import app.adcheck.ad.domain.check.CopyValidator;
import app.adcheck.ad.domain.context.AdBrand;
import app.adcheck.ad.domain.context.AdContext;
import app.adcheck.ad.domain.context.AdFact;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.ad.domain.write.EngineResult;
import app.adcheck.platform.ai.ChatLlmClient;
import app.adcheck.platform.ai.ModelConfig;
import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.platform.config.AdcheckProperties;

/**
 * A 확인 (실제 AI): 같은 브리프로 3번 만들어도 3번 모두 자동 검사·법규 검수를 통과한다.
 * ./gradlew test -Plive --tests '*LiveEngineTest'  (fal.ai 또는 Gemini 키: 환경 변수나 backend/local.properties)
 * fal.ai는 실행할 때마다 비용이 들고, Gemini 무료 키는 하루 요청 한도에 걸릴 수 있다 (브리프 15개 × 3회).
 */
@Tag("live")
class LiveEngineTest {

	static final JsonMapper mapper = JsonMapper.builder().build();

	static Stream<Arguments> briefs() throws Exception {
		String only = System.getProperty("adcheck.live.only");
		var all = allBriefs();
		return only == null || only.isBlank() ? all : all.filter(a -> a.get()[0].toString().equals(only));
	}

	static Stream<Arguments> allBriefs() throws Exception {
		JsonNode root = mapper.readTree(new ClassPathResource("fixtures/briefs.json").getInputStream());
		List<Arguments> out = new ArrayList<>();
		for (JsonNode b : root.path("brands")) {
			List<AdFact> facts = new ArrayList<>();
			int i = 1;
			for (JsonNode f : b.path("facts")) {
				facts.add(new AdFact(UUID.randomUUID(), "fact_%02d".formatted(i++), f.path("content").asString(),
						f.path("evidence").asString(null)));
			}
			var tone = b.path("tone");
			AdBrand brand = new AdBrand(UUID.randomUUID(), b.path("name").asString(), b.path("target").asString(),
					new AdBrand.Tone(tone.path("honorific").asBoolean(), tone.path("emoji").asBoolean(),
							tone.path("personality").asString()),
					AdBrand.Category.GENERAL,
					mapper.convertValue(b.path("forbiddenTerms"), mapper.getTypeFactory().constructCollectionType(List.class, String.class)),
					new AdBrand.Design(b.path("primaryColor").asString(), null, null));
			var product = new app.adcheck.ad.domain.context.AdProduct(UUID.randomUUID(), brand.id(), b.path("productName").asString(),
					b.path("price").asString(), b.path("salesUrl").asString(null));
			var ctx = new AdContext(brand, product, facts, List.of());
			int n = 1;
			for (JsonNode br : b.path("briefs")) {
				String key = br.path("key").asString();
				var fact = ctx.fact(key).orElseThrow();
				Brief brief = Samples.createBrief(brand.id(), product.id(), Goal.valueOf(br.path("goal").asString()),
						TemplateType.valueOf(br.path("template").asString()), fact.content(), key, List.of(key), null, null,
						mapper.convertValue(br.path("notes"), mapper.getTypeFactory().constructCollectionType(List.class, String.class)));
				out.add(Arguments.of(b.path("key").asString() + "#" + n++, brief, ctx));
			}
		}
		return out.stream();
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("briefs")
	void sameBriefPassesThreeTimes(String name, Brief brief, AdContext ctx) {
		String falKey = setting("FAL_KEY", "adcheck.fal.api-key");
		String openrouterKey = setting("OPENROUTER_API_KEY", "adcheck.openrouter.api-key");
		String geminiKey = setting("GEMINI_API_KEY", "adcheck.gemini.api-key");
		assertThat(falKey != null || openrouterKey != null || geminiKey != null)
				.as("fal.ai·OpenRouter·Gemini 키 중 하나 (환경 변수 FAL_KEY / OPENROUTER_API_KEY / GEMINI_API_KEY 또는 local.properties)")
				.isTrue();
		var props = new AdcheckProperties("http://localhost:3000", null, null, null,
				new AdcheckProperties.Fal("https://fal.run/openrouter/router/openai/v1", falKey, "BASIC", java.time.Duration.ofSeconds(120)),
				null, null, null, new AdcheckProperties.Limits(20, 2));
		var gemini = new app.adcheck.platform.config.GeminiProperties(geminiKey, "https://generativelanguage.googleapis.com/v1beta/openai",
				"gemini-3.6-flash", "gemini-3.5-flash-lite", java.time.Duration.ofSeconds(120));
		var models = new FixedModels();
		var openrouter = new app.adcheck.platform.config.OpenRouterProperties(openrouterKey, "https://openrouter.ai/api/v1",
				java.time.Duration.ofSeconds(120));
		// 모델 비교: LLM_PROVIDER·LLM_MODEL·LLM_FALLBACK_MODEL로 서버와 같은 방법으로 바꾼다
		var llm = new app.adcheck.platform.config.LlmProperties(setting("LLM_PROVIDER", "adcheck.llm.provider"),
				setting("LLM_MODEL", "adcheck.llm.model"), setting("LLM_FALLBACK_MODEL", "adcheck.llm.fallback-model"), null);
		var engine = new app.adcheck.ad.application.write.CopyEngine(new app.adcheck.ad.adapter.out.ai.PromptCopyAi(new ChatLlmClient(org.springframework.web.client.RestClient.builder(), models, props,
				openrouter, gemini, llm), new PromptAssembler(), mapper), props.limits().maxRetries());

		for (int run = 1; run <= 3; run++) {
			long start = System.currentTimeMillis();
			EngineResult r = engine.run(brief, ctx, s -> {
			});
			assertThat(CopyValidator.validate(r.copy(), brief, ctx)).isEmpty();
			assertThat(ComplianceRules.check(r.copy(), ctx)).isEmpty();
			BigDecimal cost = r.usages().stream().map(LlmUsage::costUsd).filter(Objects::nonNull)
					.reduce(BigDecimal.ZERO, BigDecimal::add);
			System.out.printf("[live] %s run %d: attempts=%d cost=$%s time=%dms%n", name, run, r.copyAttempts(), cost,
					System.currentTimeMillis() - start);
		}
	}

	/** 환경 변수 또는 backend/local.properties */
	static String setting(String env, String property) {
		String v = System.getenv(env);
		if (v != null && !v.isBlank()) return v;
		var file = java.nio.file.Path.of("local.properties");
		if (!java.nio.file.Files.exists(file)) return null;
		var p = new java.util.Properties();
		try (var in = java.nio.file.Files.newInputStream(file)) {
			p.load(in);
		} catch (java.io.IOException e) {
			return null;
		}
		String value = p.getProperty(property);
		return value == null || value.isBlank() ? null : value.strip();
	}

	/** DB 없이 V1__init.sql과 같은 시작용 배정을 쓴다. */
	static class FixedModels extends ModelConfig {
		FixedModels() {
			super(null);
		}

		@Override
		public Models get(app.adcheck.shared.domain.ai.Stage stage, String tier) {
			return switch (stage) {
				case BRIEF -> new Models("google/gemini-3.5-flash-lite", "openai/gpt-6-luna");
				case PLAN, COPY -> new Models("anthropic/claude-sonnet-5.5", "google/gemini-3.8-flash");
				case REVIEW -> new Models("openai/gpt-6.1-sol", "google/gemini-3.8-flash");
				case PHOTO, PHOTO_KIND, FACTS, MATERIALS, REVIEWS, SPECS -> new Models("google/gemini-3.8-flash", "openai/gpt-6.1-sol");
				case DESIGN -> new Models("anthropic/claude-sonnet-5.5", "google/gemini-3.8-flash");
			};
		}
	}
}
