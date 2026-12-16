package app.adcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.adcheck.ad.adapter.out.ai.BriefNormalizer;
import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.ad.adapter.out.ai.PromptCopyAi;
import app.adcheck.ad.application.port.AiFailure;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.catalog.adapter.out.ai.DocumentFactExtractor;
import app.adcheck.catalog.adapter.out.ai.FactPrompts;
import app.adcheck.catalog.adapter.out.ai.FactSuggester;
import app.adcheck.catalog.adapter.out.ai.PhotoKindSuggester;
import app.adcheck.catalog.adapter.out.ai.ReviewSuggester;
import app.adcheck.catalog.adapter.out.ai.SpecSuggester;
import app.adcheck.catalog.application.port.FactSuggesterAi;
import app.adcheck.catalog.application.port.PhotoKindAi;
import app.adcheck.catalog.application.port.ReviewSuggesterAi;
import app.adcheck.catalog.application.port.SpecSuggesterAi;
import app.adcheck.catalog.domain.DocumentFacts;
import app.adcheck.page.adapter.out.ai.PagePrompts;
import app.adcheck.page.adapter.out.ai.PageWriter;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.platform.ai.LlmCall;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.platform.ai.LlmResult;
import app.adcheck.shared.domain.ai.LlmUsage;
import app.adcheck.shared.domain.ai.UsageCarrying;
import app.adcheck.support.Samples;

/**
 * 모든 AI 호출부가 실패한 시도의 사용량 줄을 잃지 않는다.
 * 라우터가 예비로 넘겨 답을 받은 경우(LlmResult.failed)와 끝내 실패한 경우(LlmException.usages),
 * 라우터를 거치지 않은 실패(한 줄 "failed")를 가짜 AI로 본다. 실제 AI는 부르지 않는다.
 */
class FailedAttemptUsageTest {

	final JsonMapper mapper = JsonMapper.builder().build();

	static LlmUsage failedRow(LlmCall call, String model, String cost) {
		return new LlmUsage(call.stage(), "failed:" + model, 0, 0, cost == null ? null : new BigDecimal(cost), 3);
	}

	/** 1순위가 거절(요금 나감)하고 예비가 답한 것처럼 */
	static LlmClient fallbackAnswers(Function<LlmCall, String> answer) {
		return call -> new LlmResult(answer.apply(call), new LlmUsage(call.stage(), "backup", 10, 5, new BigDecimal("0.001"), 7),
				List.of(failedRow(call, "first", "0.02")));
	}

	/** 두 곳 다 실패한 것처럼 (라우터가 줄을 채운 예외) */
	static final LlmClient ROUTER_FAILS = call -> {
		throw new LlmException(LlmException.Kind.REFUSED, "거절", new BigDecimal("0.03"))
				.withUsages(List.of(failedRow(call, "first", null), failedRow(call, "second", "0.03")));
	};

	/** 라우터를 거치지 않은 실패 (한 제공자 경로) */
	static final LlmClient PLAIN_FAILS = call -> {
		throw new LlmException(LlmException.Kind.UNAVAILABLE, "연결 안 됨");
	};

	static List<String> models(List<LlmUsage> usages) {
		return usages.stream().map(LlmUsage::model).toList();
	}

	@Test
	void copyKeepsFailedAttemptsOnSuccessAndOnFailure() {
		var ok = new PromptCopyAi(fallbackAnswers(c -> "{\"angle\":\"a\",\"hook\":\"h\",\"cards\":[]}"), new PromptAssembler(), mapper)
				.plan(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx());
		assertThat(models(ok.usages())).containsExactly("failed:first", "backup");

		assertThatThrownBy(() -> new PromptCopyAi(ROUTER_FAILS, new PromptAssembler(), mapper)
				.plan(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx()))
				.isInstanceOf(AiFailure.class)
				.satisfies(e -> assertThat(models(((AiFailure) e).usages())).containsExactly("failed:first", "failed:second"));
	}

	@Test
	void briefReaderKeepsFailedAttempts() {
		var ok = new BriefNormalizer(fallbackAnswers(c -> "{}"), new PromptAssembler(), mapper).extract("광고", Samples.ctx());
		assertThat(models(ok.usages())).containsExactly("failed:first", "backup");
		var failed = new BriefNormalizer(ROUTER_FAILS, new PromptAssembler(), mapper).extract("광고", Samples.ctx());
		assertThat(failed.succeeded()).isFalse();
		assertThat(models(failed.usages())).containsExactly("failed:first", "failed:second");
	}

	@Test
	void catalogSuggestersKeepFailedAttempts() {
		var facts = new FactSuggester(fallbackAnswers(c -> "{\"facts\":[]}"), new FactPrompts(), mapper).suggest(Samples.ctx(), "페이지", List.of());
		assertThat(models(facts.usages())).containsExactly("failed:first", "backup");
		assertThatThrownBy(() -> new FactSuggester(ROUTER_FAILS, new FactPrompts(), mapper).suggest(Samples.ctx(), "페이지", List.of()))
				.isInstanceOf(FactSuggesterAi.Failed.class)
				.satisfies(e -> assertThat(models(((FactSuggesterAi.Failed) e).usages())).containsExactly("failed:first", "failed:second"));

		var specs = new SpecSuggester(fallbackAnswers(c -> "{\"lines\":[]}"), mapper, new FactPrompts()).suggest("페이지");
		assertThat(models(specs.usages())).containsExactly("failed:first", "backup");
		assertThatThrownBy(() -> new SpecSuggester(ROUTER_FAILS, mapper, new FactPrompts()).suggest("페이지"))
				.isInstanceOf(SpecSuggesterAi.Failed.class)
				.satisfies(e -> assertThat(((SpecSuggesterAi.Failed) e).usages()).hasSize(2));

		var reviews = new ReviewSuggester(fallbackAnswers(c -> "{\"quotes\":[]}"), mapper, new FactPrompts()).suggest("페이지");
		assertThat(models(reviews.usages())).containsExactly("failed:first", "backup");
		assertThatThrownBy(() -> new ReviewSuggester(PLAIN_FAILS, mapper, new FactPrompts()).suggest("페이지"))
				.isInstanceOf(ReviewSuggesterAi.Failed.class)
				.satisfies(e -> assertThat(models(((ReviewSuggesterAi.Failed) e).usages())).containsExactly(LlmException.FAILED_MODEL));

		byte[] photo = Samples.photo(java.awt.Color.WHITE, java.awt.Color.BLACK);
		var kind = new PhotoKindSuggester(fallbackAnswers(c -> "PRODUCT"), new FactPrompts(), mapper).judge(photo, "image/jpeg");
		assertThat(models(kind.usages())).containsExactly("failed:first", "backup");
		assertThatThrownBy(() -> new PhotoKindSuggester(ROUTER_FAILS, new FactPrompts(), mapper).judge(photo, "image/jpeg"))
				.isInstanceOf(PhotoKindAi.Failed.class)
				.satisfies(e -> assertThat(((PhotoKindAi.Failed) e).usages()).hasSize(2));
	}

	@Test
	void pageWriterReturnsEveryRowAndItsFailureCarriesThem() {
		var writer = new PageWriter(fallbackAnswers(c -> "{\"title\":\"제목\",\"sections\":[]}"), new PagePrompts(), mapper);
		var written = writer.write(PageKind.BLOG, Samples.sheet(), PageOptions.defaults());
		assertThat(models(written.usages())).containsExactly("failed:first", "backup");

		var failing = new PageWriter(ROUTER_FAILS, new PagePrompts(), mapper);
		assertThatThrownBy(() -> failing.write(PageKind.BLOG, Samples.sheet(), PageOptions.defaults()))
				.satisfies(e -> assertThat(models(UsageCarrying.of(e))).containsExactly("failed:first", "failed:second"));
		// 라우터를 거치지 않은 실패도 한 줄은 남는다
		var plain = new PageWriter(PLAIN_FAILS, new PagePrompts(), mapper);
		assertThatThrownBy(() -> plain.write(PageKind.BLOG, Samples.sheet(), PageOptions.defaults()))
				.satisfies(e -> assertThat(UsageCarrying.of(e)).singleElement().satisfies(u -> {
					assertThat(u.model()).isEqualTo(LlmException.FAILED_MODEL);
					assertThat(u.provider()).isNull();
				}));
	}

	@Test
	void documentReaderReturnsEveryRowAndItsFailureCarriesThem() {
		var pages = List.of(new DocumentFacts.Page("1쪽", "무게 320g"));
		var ok = new DocumentFactExtractor(fallbackAnswers(c -> "{\"facts\":[]}"), mapper).extract("가방", "a.pdf", pages);
		assertThat(models(ok.usages())).containsExactly("failed:first", "backup");
		assertThatThrownBy(() -> new DocumentFactExtractor(ROUTER_FAILS, mapper).sort("브랜드", List.of(), "a.pdf", pages))
				.satisfies(e -> assertThat(UsageCarrying.of(e)).hasSize(2));
	}

	/** 답은 왔는데 JSON으로 읽지 못하면, 앞선 실패와 이번 답의 비용 줄이 예외에 실린다 (한 번씩만) */
	@Test
	void unreadableAnswerCarriesEarlierFailuresAndThisAnswer() {
		LlmClient garbage = fallbackAnswers(c -> "JSON이 아닌 답");
		var writer = new PageWriter(garbage, new PagePrompts(), mapper);
		var draft = new app.adcheck.page.domain.PageDraft("제목", List.of());
		for (Runnable call : List.<Runnable>of(
				() -> writer.write(PageKind.BLOG, Samples.sheet(), PageOptions.defaults()),
				() -> writer.repair(Samples.sheet(), draft, List.of()),
				() -> writer.review(Samples.sheet(), draft))) {
			assertThatThrownBy(call::run).isInstanceOf(LlmException.class)
					.satisfies(e -> assertThat(models(UsageCarrying.of(e))).containsExactly("failed:first", "backup"));
		}
		var pages = List.of(new DocumentFacts.Page("1쪽", "무게 320g"));
		var reader = new DocumentFactExtractor(garbage, mapper);
		byte[] photo = Samples.photo(java.awt.Color.WHITE, java.awt.Color.BLACK);
		for (Runnable call : List.<Runnable>of(
				() -> reader.extract("가방", "a.pdf", pages),
				() -> reader.sort("브랜드", List.of(), "a.pdf", pages),
				() -> reader.read("a.png", "1쪽", photo, "image/jpeg"))) {
			assertThatThrownBy(call::run).isInstanceOf(LlmException.class)
					.satisfies(e -> assertThat(models(UsageCarrying.of(e))).containsExactly("failed:first", "backup"));
		}
	}
}
