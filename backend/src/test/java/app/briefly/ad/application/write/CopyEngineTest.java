package app.briefly.ad.application.write;

import app.briefly.ad.domain.write.CatalogCardCopy;

import app.briefly.ad.domain.write.CopyNormalizer;
import app.briefly.ad.domain.check.ReviewIssues;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyNotice;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.CoverOption;
import app.briefly.ad.domain.JobStage;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.shared.domain.ai.Stage;
import app.briefly.ad.domain.write.ReviewRound;
import app.briefly.ad.adapter.out.ai.PromptAssembler;
import app.briefly.platform.config.BrieflyProperties;
import app.briefly.support.Samples;
import app.briefly.support.ScriptedLlmClient;

class CopyEngineTest {

	JsonMapper mapper = JsonMapper.builder().build();
	BrieflyProperties props = new BrieflyProperties(null, null, null, null, null, null, null, null,
			new BrieflyProperties.Limits(20, 2));

	String good = copyJson(Samples.productIntro());
	String tooLong = good.replace("하루 종일 가방에 넣고 다녀도 부담 없는 무게예요", "가".repeat(90));
	String forbidden = good.replace("뚜껑까지 식기세척기에 넣어도 괜찮아요", "업계 최고의 세척 편의성");

	@Test
	void photoOnlyRepairsReviewedCaptionWithoutChangingCatalogCards() {
		var llm = new ScriptedLlmClient().on(Stage.COPY,
				"{\"caption\":\"시험 문장\",\"hashtags\":[\"#텀블러\"]}",
				"{\"caption\":\"고친 캡션\",\"items\":[{\"card\":1,\"slot\":\"title\",\"text\":\"AI가 바꾼 이름\"}]}")
				.on(Stage.REVIEW, "{\"issues\":[{\"card\":0,\"slot\":\"caption\",\"text\":\"시험 문장\",\"rule\":\"과장\",\"reason\":\"캡션 수정\"}]}", "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(TemplateType.PHOTO_ONLY), Samples.ctx(), stage -> {});
		assertThat(result.copy().caption()).isEqualTo("고친 캡션");
		assertThat(result.copy().cards().getFirst().text("title")).isEqualTo(Samples.product().name());
		assertThat(result.copy().cards().getLast().slots()).isEmpty();
		assertThat(llm.count(Stage.PLAN)).isZero();
		assertThat(llm.count(Stage.REVIEW)).isEqualTo(2);
	}

	@Test
	void catalogNamesAreClippedAtUnicodeCharacterLimits() {
		var ctx = Samples.ctx();
		var b = ctx.brand();
		var p = ctx.product();
		var longContext = new app.briefly.ad.domain.context.AdContext(
				new app.briefly.ad.domain.context.AdBrand(b.id(), "브".repeat(21), b.target(), b.tone(), b.category(), b.forbiddenTerms(), b.design()),
				new app.briefly.ad.domain.context.AdProduct(p.id(), p.brandId(), "😀".repeat(31), null, null), ctx.facts(), List.of());
		var copy = CatalogCardCopy.fill(new CopyResult(TemplateType.PHOTO_ONLY, List.of(), "캡션", List.of()),
				Samples.brief(TemplateType.PHOTO_ONLY), longContext);
		assertThat(copy.cards().getFirst().text("title")).isEqualTo("😀".repeat(30));
		assertThat(copy.cards().getFirst().text("subtitle")).isEqualTo("브".repeat(20));
	}

	@Test
	void photoOnlyWritesCaptionWithoutPlanningAndReviewsOnlyCaption() {
		for (String version : List.of("v1", "v2")) {
			var llm = new ScriptedLlmClient().on(Stage.COPY,
					"{\"caption\":\"가볍게 들고 다니는 텀블러\",\"hashtags\":[\"#텀블러\"]}")
					.on(Stage.REVIEW, "{\"issues\":[]}");
			var ai = new app.briefly.ad.adapter.out.ai.PromptCopyAi(llm, new PromptAssembler(version), mapper);
			var brief = Samples.brief(TemplateType.PHOTO_ONLY);
			var result = new CopyEngine(ai, 0).run(brief, Samples.ctx(), stage -> {});
			assertThat(result.plan()).isNull();
			assertThat(result.copy().cards()).hasSize(2);
			assertThat(result.copy().cards().getFirst().text("title")).isEqualTo(Samples.product().name());
			assertThat(result.copy().cards().getFirst().text("subtitle")).isEqualTo(Samples.brand().name());
			assertThat(result.copy().cards().getLast().slots()).isEmpty();
			assertThat(llm.count(Stage.PLAN)).isZero();
			assertThat(llm.count(Stage.COPY)).isEqualTo(1);
			assertThat(llm.count(Stage.REVIEW)).isEqualTo(1);
			assertThat(llm.calls.getFirst().system()).contains("캡션과 해시태그만");
			var reviewed = llm.calls.getLast().user().split("검사할 카피")[1];
			assertThat(reviewed).contains("\"cards\":[]", "가볍게 들고 다니는 텀블러");
			assertThat(validPhotoCopy(result.copy(), brief)).isTrue();
		}
	}

	private boolean validPhotoCopy(CopyResult copy, app.briefly.ad.domain.Brief brief) {
		return app.briefly.ad.domain.check.CopyValidator.validate(copy, brief, Samples.ctx()).isEmpty();
	}

	@Test
	void photoOnlyEditsKeepLengthChecksAndCaptionCompliance() {
		var brief = Samples.brief(TemplateType.PHOTO_ONLY);
		var copy = CatalogCardCopy.fill(new CopyResult(brief.template(), List.of(), "평소 쓰는 텀블러", List.of("#텀블러")), brief, Samples.ctx());
		var llm = new ScriptedLlmClient().on(Stage.REVIEW, "{\"issues\":[]}");
		var engine = engine(llm);
		assertThatThrownBy(() -> engine.rewriteCard(brief, Samples.ctx(), copy, 2, "다시"))
				.hasMessageContaining("글이 없어");
		var cards = new ArrayList<>(copy.cards());
		cards.set(0, cards.getFirst().withSlotText("title", "최고의 제품"));
		assertThat(engine.checkEdit(brief, Samples.ctx(), copy.withCards(cards), copy).hard()).isEmpty();
		cards.set(0, cards.getFirst().withSlotText("title", "가".repeat(31)));
		assertThat(engine.checkEdit(brief, Samples.ctx(), copy.withCards(cards), copy).hard()).anyMatch(p -> p.ruleLabel().equals("글자 수"));
		assertThat(engine.checkEdit(brief, Samples.ctx(), copy.withCaption("질병 치료"), copy).hard()).isNotEmpty();
		assertThat(engine.checkEdit(brief, Samples.ctx(), copy.withHashtags(List.of("#1", "#2", "#3", "#4", "#5", "#6")), copy).hard())
				.anyMatch(p -> p.ruleLabel().equals("해시태그 수"));
		assertThat(llm.count(Stage.COPY)).isZero();
	}

	@Test
	void styleIsFixedOnceAndOnlyFlaggedSlotsChange() {
		var raw = good.replace("오늘부터 따뜻하게", "지금 만나보세요");
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, raw,
				"{\"items\":[{\"card\":8,\"slot\":\"title\",\"text\":\"내 텀블러를 골라요\"},{\"card\":1,\"slot\":\"title\",\"text\":\"건드리면 안 됨\"}]}")
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
		assertThat(result.copy().cards().getLast().text("title")).isEqualTo("내 텀블러를 골라요");
		assertThat(result.copy().cards().getFirst()).isEqualTo(Samples.productIntro().cards().getFirst());
		assertThat(llm.count(Stage.COPY)).isEqualTo(2);
		assertThat(llm.count(Stage.REVIEW)).isEqualTo(2);
		assertThat(result.copyAttempts()).isEqualTo(1);
		assertThat(llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList().getLast().user())
				.contains("이전에 지적된 표현", "만나보세요");
	}

	@Test
	void failedStyleFixKeepsOriginalWithoutRetrying() {
		for (String fix : List.of("깨진 JSON", "{\"items\":[]}",
				"{\"items\":[{\"card\":8,\"slot\":\"title\",\"text\":\"가가가가가가가가가가가가가가가가가가가가\"}]}")) {
			var raw = good.replace("오늘부터 따뜻하게", "지금 만나보세요");
			var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, raw, fix)
					.on(Stage.REVIEW, "{\"issues\":[]}");
			var result = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
			assertThat(result.copy().cards().getLast().text("title")).isEqualTo("지금 만나보세요");
			assertThat(result.copyAttempts()).isEqualTo(1);
			assertThat(llm.count(Stage.COPY)).isEqualTo(2);
		}
	}

	@Test
	void unavailableStyleFixKeepsOriginal() {
		var raw = good.replace("오늘부터 따뜻하게", "지금 만나보세요");
		var scripted = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, raw)
				.on(Stage.REVIEW, "{\"issues\":[]}");
		app.briefly.platform.ai.LlmClient llm = call -> {
			if (call.stage() == Stage.COPY && scripted.count(Stage.COPY) == 1) {
				throw new app.briefly.platform.ai.LlmException(
						app.briefly.platform.ai.LlmException.Kind.UNAVAILABLE, "시험용 호출 실패");
			}
			return scripted.complete(call);
		};
		var result = new CopyEngine(new app.briefly.ad.adapter.out.ai.PromptCopyAi(llm, new PromptAssembler(), mapper), props.limits().maxRetries())
				.run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
		assertThat(result.copy().cards().getLast().text("title")).isEqualTo("지금 만나보세요");
		assertThat(result.copyAttempts()).isEqualTo(1);
	}

	@Test
	void styleFixThatFailsComplianceKeepsOriginal() {
		var raw = good.replace("오늘부터 따뜻하게", "지금 만나보세요");
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, raw,
				"{\"items\":[{\"card\":8,\"slot\":\"title\",\"text\":\"염증 치료\"}]}")
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
		assertThat(result.copy().cards().getLast().text("title")).isEqualTo("지금 만나보세요");
		assertThat(result.copyAttempts()).isEqualTo(1);
	}

	@Test
	void rewrittenStyleIsSavedAndOnlyDirectEditsWarn() {
		var copy = Samples.productIntro();
		var card = copy.cards().getLast();
		var slots = card.slots().stream().map(slot -> new SlotCopy(slot.name(),
				slot.name().equals("title") ? "지금 만나보세요" : slot.text(), slot.factIds(), slot.generalKnowledge())).toList();
		var llm = new ScriptedLlmClient().on(Stage.COPY, mapper.writeValueAsString(Map.of("slots", slots)))
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).rewriteCard(Samples.brief(copy.template()), Samples.ctx(), copy, 8, "다시 쓰기");
		// 카드 다시 쓰기는 AI 티 때문에 막거나 다시 부르지 않는다 (검수 기록도 통과로)
		assertThat(result.reviews().getLast().passed()).isTrue();
		assertThat(llm.count(Stage.COPY)).isEqualTo(1);
		var check = engine(llm).checkEdit(Samples.brief(copy.template()), Samples.ctx(), result.copy());
		assertThat(check.hard()).isEmpty();
		assertThat(check.warnings()).singleElement().matches(p -> p.ruleLabel().equals("AI 티"));
	}

	@Test
	void onlyValidCoverOptionRemainsWithoutExtraCalls() {
		var copy = Samples.productIntro();
		var valid = new CoverOption("QUESTION", "출근길 커피는?", "가방에 담는 데일리 텀블러", null);
		var raw = new CopyResult(copy.template(), copy.cards(), copy.caption(), copy.hashtags(), List.of(
				new CoverOption("SCENE", "가".repeat(19), "부제", List.of()),
				new CoverOption("PROOF", "최고의 텀블러", "부제", List.of()), valid));
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, mapper.writeValueAsString(raw))
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(copy.template()), Samples.ctx(), stage -> {});
		assertThat(result.copy().coverOptions()).containsExactly(valid);
		assertThat(result.copyAttempts()).isEqualTo(1);
		assertThat(llm.count(Stage.COPY)).isEqualTo(1);
		assertThat(llm.count(Stage.REVIEW)).isEqualTo(1);
		assertThat(llm.calls.stream().filter(c -> c.stage() == Stage.REVIEW).findFirst().orElseThrow().user())
				.doesNotContain("출근길 커피는?");
	}

	@Test
	void legacyCopyJsonHasEmptyOptions() {
		assertThat(mapper.readValue(good, CopyResult.class).coverOptions()).isEmpty();
		assertThat(Samples.productIntro().coverOptions()).isEmpty();
	}

	@Test
	void coverOptionsAreTrimmedDeduplicatedAndLimited() {
		var copy = Samples.productIntro();
		var first = new CoverOption("QUESTION", "새 제목", "부제", List.of());
		var second = new CoverOption("SCENE", "다음 제목", "부제", List.of());
		var raw = new CopyResult(copy.template(), copy.cards(), copy.caption(), copy.hashtags(), List.of(
				new CoverOption("QUESTION", copy.cards().getFirst().text("title"), "부제", List.of()),
				new CoverOption("QUESTION", " 새 제목 ", " 부제 ", null), first, second,
				new CoverOption("PAIN", "세 번째 제목", "부제", List.of())));
		assertThat(CopyNormalizer.filterCoverOptions(raw, Samples.brief(copy.template()), Samples.ctx()).coverOptions())
				.containsExactly(first, second, new CoverOption("PAIN", "세 번째 제목", "부제", List.of()));
	}

	@Test
	void optionThatDropsOnlyKeyFactIsDiscarded() {
		var sample = Samples.productIntro();
		var cards = sample.cards().stream().map(card -> new CardCopy(card.index(), card.role(), card.photoKind(),
				card.slots().stream().map(slot -> new SlotCopy(slot.name(), card.index() == 4 ? "가볍게 다녀요" : slot.text(),
						card.index() == 1 ? List.of("fact_01") : slot.factIds().stream().filter(id -> !id.equals("fact_01")).toList(),
						slot.generalKnowledge())).toList())).toList();
		var raw = new CopyResult(sample.template(), cards, sample.caption(), sample.hashtags(),
				List.of(new CoverOption("SCENE", "새 표지", "새 부제", List.of())));
		assertThat(CopyNormalizer.filterCoverOptions(raw, Samples.brief(raw.template()), Samples.ctx()).coverOptions()).isEmpty();
	}

	@Test
	void optionWithUnknownFactIsDiscardedWhileExistingProblemsAreAllowed() {
		var sample = Samples.productIntro();
		var cards = new ArrayList<>(sample.cards());
		var old = cards.get(1);
		cards.set(1, new CardCopy(old.index(), old.role(), old.photoKind(), old.slots().stream()
				.map(slot -> new SlotCopy(slot.name(), "가".repeat(100), slot.factIds(), false)).toList()));
		var valid = new CoverOption("SCENE", "새 표지", "새 부제", List.of("fact_02"));
		var raw = new CopyResult(sample.template(), cards, sample.caption(), sample.hashtags(), List.of(
				new CoverOption("QUESTION", "없는 근거", "부제", List.of("missing")), valid));
		assertThat(CopyNormalizer.filterCoverOptions(raw, Samples.brief(raw.template()), Samples.ctx()).coverOptions()).containsExactly(valid);
	}

	@Test
	void malformedOptionIsDiscardedWithoutRetry() {
		var raw = good.substring(0, good.length() - 1) + ",\"coverOptions\":[null,42,{\"title\":{}}]}";
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, raw).on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
		assertThat(result.copy().coverOptions()).isEmpty();
		assertThat(llm.count(Stage.COPY)).isEqualTo(1);
	}

	@Test
	void passesFirstTime() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{\"angle\":\"a\",\"cards\":[]}").on(Stage.COPY, good)
				.on(Stage.REVIEW, "{\"issues\":[]}");
		List<JobStage> stages = new ArrayList<>();
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stages::add);
		assertThat(r.copyAttempts()).isEqualTo(1);
		assertThat(r.copy().cards()).hasSize(8);
		assertThat(r.reviews()).singleElement().matches(ReviewRound::passed);
		assertThat(r.usages()).hasSize(3);
		assertThat(stages).containsExactly(JobStage.PLAN, JobStage.COPY, JobStage.REVIEW);
	}

	@Test
	void excessHashtagsAreDeduplicatedAndLimitedWithoutRetry() {
		var original = Samples.productIntro();
		var raw = new CopyResult(original.template(), original.cards(), original.caption(),
				List.of(" 텀블러 ", "#보온", "#텀블러", "#일상", "#데일리", "#온기로", "#출근"));
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, copyJson(raw))
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		assertThat(r.copy().hashtags()).containsExactly("#텀블러", "#보온", "#일상", "#데일리", "#온기로");
		assertThat(r.copyAttempts()).isEqualTo(1);
		assertThat(llm.count(Stage.COPY)).isEqualTo(1);
		assertThat(r.reviews()).singleElement().matches(ReviewRound::passed);
	}

	@Test
	void failedShorteningUsesTargetedFixWithCurrentLength() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}")
				.on(Stage.COPY, tooLong, "{\"items\":[]}", "{\"items\":[{\"card\":5,\"slot\":\"body\",\"text\":\"외출할 때 챙겨도 짐이 덜해요\",\"factIds\":[\"fact_02\"]}]}")
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
		assertThat(result.copyAttempts()).isEqualTo(1);
		assertThat(result.copy().cards().get(4).text("body")).isEqualTo("외출할 때 챙겨도 짐이 덜해요");
		var calls = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList();
		assertThat(calls).hasSize(3);
		assertThat(calls.get(1).user()).contains("## 줄일 문장", "지금 90자");
		assertThat(calls.get(2).user()).contains("## 고칠 칸", "지금 90자", "최대 70자");
		assertThat(result.copy().cards().getFirst()).isEqualTo(Samples.productIntro().cards().getFirst());
	}

	@Test
	void aiReviewIssueIsFixedInPlaceAndReviewedAgain() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}")
				.on(Stage.COPY, good, """
						{"items": [{"card": 4, "slot": "body", "text": "95℃ 물이 12시간 뒤 62℃, 자체 시험 결과예요", "factIds": ["fact_01"]},
						           {"card": 1, "slot": "title", "text": "고치라고 하지 않은 칸"}],
						 "caption": "지적받지 않은 캡션", "hashtags": null}
						""")
				.on(Stage.REVIEW, "{\"issues\":[{\"card\":4,\"slot\":\"body\",\"text\":\"자체 시험으로 확인했어요\",\"rule\":\"거짓·과장\",\"reason\":\"수치 과장\"}]}",
						"{\"issues\":[]}");
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		// 전체를 다시 쓰지 않고 걸린 칸만 고쳐 한 번에 통과
		assertThat(r.copyAttempts()).isEqualTo(1);
		assertThat(llm.count(Stage.COPY)).isEqualTo(2);
		assertThat(llm.count(Stage.REVIEW)).isEqualTo(2);
		assertThat(r.copy().cards().get(3).text("body")).isEqualTo("95℃ 물이 12시간 뒤 62℃, 자체 시험 결과예요");
		// 고치라고 하지 않은 칸·캡션은 그대로
		var original = Samples.productIntro();
		assertThat(r.copy().cards().getFirst().text("title")).isEqualTo(original.cards().getFirst().text("title"));
		assertThat(r.copy().caption()).isEqualTo(original.caption());
		var fixCall = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList().get(1);
		assertThat(fixCall.user()).contains("card 4 / slot body", "거짓·과장", "## 이전에 지적된 표현", "- 자체 시험으로 확인했어요");
		assertThat(r.reviews()).extracting(ReviewRound::passed).containsExactly(false, true);
	}

	/** 실제 광고에서 발견: 검수 AI가 "해당 없음" 지적과 제품명만 든 지적을 내서 쓸데없이 다시 썼다 */
	@Test
	void reviewNoiseIsIgnored() {
		assertThat(ReviewIssues.notAProblem("해당 없음", "문제 없음")).isTrue();
		assertThat(ReviewIssues.notAProblem("거짓·과장", "문제 없음으로 보입니다")).isTrue();
		assertThat(ReviewIssues.notAProblem("거짓·과장", "수치 과장")).isFalse();
		var ctx = Samples.ctx();
		assertThat(ReviewIssues.onlyNames("데일리 텀블러", ctx)).isTrue();
		assertThat(ReviewIssues.onlyNames(ctx.brand().name() + " 데일리 텀블러 480ml", ctx)).isTrue();
		assertThat(ReviewIssues.onlyNames("하루 종일 따뜻한 텀블러", ctx)).isFalse();
		// 지적이 이것뿐이면 검수 통과로 본다
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, good).on(Stage.REVIEW, """
				{"issues": [{"card": 8, "slot": "title", "text": "오늘부터 따뜻하게", "rule": "해당 없음", "reason": "문제 없음"},
				            {"card": 2, "slot": "title", "text": "데일리 텀블러 480ml", "rule": "브랜드 정보에 없는 사실", "reason": "근거 없음"}]}
				""");
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		assertThat(r.reviews()).singleElement().matches(ReviewRound::passed);
	}

	/** 실제 AI에서 발견: 검수 답이 JSON이 아니어서 작업 전체가 처음부터 다시 돌았다. 검수만 한 번 더 묻는다 */
	@Test
	void unreadableReviewIsAskedAgainInsteadOfRestartingTheJob() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, good)
				.on(Stage.REVIEW, "Wait, 잠시만요", "{\"issues\":[]}");
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		assertThat(r.copyAttempts()).isEqualTo(1);
		assertThat(llm.count(Stage.REVIEW)).isEqualTo(2);
		assertThat(llm.count(Stage.COPY)).isEqualTo(1);
	}

	@Test
	void reviewIssueWithoutCardIsPlacedOnCaptionOrHashtags() {
		var copy = Samples.productIntro();
		// AI가 card에 0을 쓰고 칸을 비운 경우: 해시태그가 든 문장이면 해시태그, 아니면 캡션
		assertThat(ReviewIssues.locate(null, "#직장인템", copy)).isEqualTo("hashtags");
		assertThat(ReviewIssues.locate("", "직장인템, 데일리텀블러", copy)).isEqualTo("hashtags");
		assertThat(ReviewIssues.locate(null, "하루 종일 따뜻하게", copy)).isEqualTo("caption");
		assertThat(ReviewIssues.locate("해시태그", null, copy)).isEqualTo("hashtags");
		assertThat(ReviewIssues.locate("캡션", null, copy)).isEqualTo("caption");
	}

	@Test
	void editedCopyBlocksRuleViolationsButOnlyWarnsOnAiReview() {
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		var llm = new ScriptedLlmClient()
				.on(Stage.REVIEW, "{\"issues\":[{\"card\":4,\"slot\":\"body\",\"rule\":\"거짓·과장\",\"reason\":\"과장\"}]}");
		var bad = engine(llm).checkEdit(brief, Samples.ctx(), mapper.readValue(forbidden, CopyResult.class));
		// 규칙 위반이면 AI 검수는 부르지 않는다
		assertThat(bad.hard()).extracting("ruleLabel").contains("최상급·절대 표현");
		assertThat(llm.count(Stage.REVIEW)).isZero();
		var warned = engine(llm).checkEdit(brief, Samples.ctx(), Samples.productIntro());
		assertThat(warned.hard()).isEmpty();
		assertThat(warned.warnings()).extracting("ruleLabel").containsExactly("거짓·과장");
	}

	@Test
	void rewritesOnlyTheChosenCardAndRetriesWithReasons() {
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		var sample = Samples.productIntro();
		var original = new CopyResult(sample.template(), sample.cards(), sample.caption(), sample.hashtags(),
				List.of(new CoverOption("SCENE", "다른 표지", "부제", List.of())));
		String longCard = "{\"index\":1,\"slots\":[{\"name\":\"title\",\"text\":\"" + "가".repeat(80) + "\"}]}";
		String shortCard = "{\"index\":1,\"slots\":[{\"name\":\"title\",\"text\":\"짧은 새 제목\"}]}";
		var llm = new ScriptedLlmClient().on(Stage.COPY, longCard, shortCard).on(Stage.REVIEW, "{\"issues\":[]}");
		var r = engine(llm).rewriteCard(brief, Samples.ctx(), original, 1, "더 짧게");
		assertThat(r.copy().cards().getFirst().text("title")).isEqualTo("짧은 새 제목");
		assertThat(r.copy().coverOptions()).isEqualTo(original.coverOptions());
		assertThat(r.copy().cards().subList(1, 8)).isEqualTo(original.cards().subList(1, 8));
		var calls = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList();
		assertThat(calls.getFirst().user()).contains("사용자 요청: 더 짧게");
		assertThat(calls.get(1).user()).contains("[글자 수]");
	}

	/** 실제 AI에서 발견: 검수가 캡션 문제의 card를 "caption"이라고 써서 JSON 읽기가 실패했다 */
	@Test
	void reviewIssueWithTextCardIsReadAsCaptionProblem() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, good).on(Stage.REVIEW,
				"{\"issues\":[{\"card\":\"caption\",\"rule\":\"과장\",\"reason\":\"캡션 과장\"}]}", "{\"issues\":[]}");
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		assertThat(r.copyAttempts()).isEqualTo(1);
		var first = r.reviews().getFirst().issues().getFirst();
		assertThat(first.card()).isZero();
		assertThat(first.slot()).isEqualTo("caption");
	}

	@Test
	void wholeCopyRewriteSelectsOnlyRequestedCardAndRetriesWhenMissing() {
		var sample = Samples.productIntro();
		var card = sample.cards().getFirst();
		var changed = new CardCopy(card.index(), card.role(), card.photoKind(), card.slots().stream()
				.map(slot -> new SlotCopy(slot.name(), slot.name().equals("title") ? "짧은 새 제목" : slot.text(),
						slot.factIds(), slot.generalKnowledge())).toList());
		var llm = new ScriptedLlmClient().on(Stage.COPY,
				mapper.writeValueAsString(Map.of("cards", List.of(sample.cards().get(1)))),
				mapper.writeValueAsString(Map.of("cards", List.of(sample.cards().get(1), changed))))
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).rewriteCard(Samples.brief(sample.template()), Samples.ctx(), sample, 1, "더 짧게");
		assertThat(result.copy().cards().getFirst().text("title")).isEqualTo("짧은 새 제목");
		assertThat(result.copy().cards().subList(1, 8)).isEqualTo(sample.cards().subList(1, 8));
		assertThat(llm.count(Stage.COPY)).isEqualTo(2);
		assertThat(llm.calls.get(1).user()).contains("JSON 형식");
	}

	/** 끝까지 길게 쓰면 실패하지 않고 코드가 칸 길이에 맞게 잘라 완성한다 (자동으로 고친 곳으로 남김) */
	@Test
	void trimsTooLongTextAfterMaxRetries() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, "not json", tooLong)
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		var body = result.copy().cards().get(4).text("body");
		assertThat(CopyValidator.length(body)).isLessThanOrEqualTo(Samples.brief(TemplateType.PRODUCT_INTRO).specs().get(4).slot("body").maxLength());
		assertThat(result.notices().stream().filter(n -> n.kind() == CopyNotice.Kind.FIXED).toList()).singleElement().satisfies(n -> {
			assertThat(n.kind()).isEqualTo(CopyNotice.Kind.FIXED);
			assertThat(n.card()).isEqualTo(5);
			assertThat(n.text()).isEqualTo(body);
		});
		assertThat(CopyValidator.validate(result.copy(), Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx())).isEmpty();
		// JSON 실패 1번 + 남은 두 시도에서 각각 전체 카피·줄이기·부분 수정. 정리 뒤 검수 한 번
		assertThat(llm.count(Stage.COPY)).isEqualTo(7);
		assertThat(result.reviews().getLast().passed()).isTrue();
	}

	/** 실제 광고에서 발견: 예비 모델이 같은 칸을 세 번 연속 길게 써서 실패했다. 넘친 칸만 줄여서 한 번에 통과시킨다. */
	@Test
	void overLongSlotIsShortenedWithoutRewritingEverything() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}")
				.on(Stage.COPY, tooLong, """
						{"items": [{"card": 5, "slot": "body", "text": "가방에 넣어도 부담 없는 무게예요"},
						           {"card": 1, "slot": "title", "text": "고치라고 하지 않은 칸"}]}
						""")
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		assertThat(r.copyAttempts()).isEqualTo(1);
		assertThat(r.copy().cards().get(4).text("body")).isEqualTo("가방에 넣어도 부담 없는 무게예요");
		// 고치라고 하지 않은 칸은 그대로
		assertThat(r.copy().cards().getFirst().text("title")).isEqualTo(Samples.productIntro().cards().getFirst().text("title"));
		assertThat(llm.count(Stage.COPY)).isEqualTo(2);
	}

	/** 실제 광고에서 발견: 고민 카드의 질문에 '일반 지식' 표시가 붙어 세 번 다 실패했다. 주장이 아닌 칸의 표시는 지운다. */
	@Test
	void knowledgeFlagOnNonClaimSlotIsDropped() {
		var c = Samples.productIntro();
		var cards = new ArrayList<>(c.cards());
		var problem = cards.get(1);
		cards.set(1, new CardCopy(2, problem.role(), null, problem.slots().stream()
				.map(s -> new SlotCopy(s.name(), s.text(), s.factIds(), true)).toList()));
		var flagged = new CopyResult(c.template(), cards, c.caption(), c.hashtags());
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		assertThat(app.briefly.ad.domain.check.CopyValidator.validate(flagged, brief, Samples.ctx()))
				.extracting("ruleLabel").contains("일반 지식");
		// 정리하면 고민 카드 질문의 표시는 사라지고 검사를 통과한다
		var normalized = CopyNormalizer.normalize(flagged, brief);
		assertThat(normalized.cards().get(1).slots()).noneMatch(app.briefly.ad.domain.SlotCopy::generalKnowledge);
		assertThat(app.briefly.ad.domain.check.CopyValidator.validate(normalized, brief, Samples.ctx())).isEmpty();
		// 장점 문장·정보형 지식 카드의 표시는 남긴다
		assertThat(CopyNormalizer.keepsKnowledgeFlag(TemplateType.PRODUCT_INTRO.cards().get(3), "body")).isTrue();
		assertThat(CopyNormalizer.keepsKnowledgeFlag(TemplateType.INFO.cards().get(1), "body")).isTrue();
	}

	@Test
	void cardNumbersAndPhotoKindsComeFromTheTemplate() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}")
				.on(Stage.COPY, scrambled())
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var r = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), s -> {
		});
		assertThat(r.copy().cards().get(2).index()).isEqualTo(3);
		assertThat(r.copy().cards().get(0).photoKind()).isEqualTo(app.briefly.ad.domain.PhotoKind.PRODUCT);
	}

	/** AI가 카드 번호를 틀리고 사진 종류를 엉뚱하게 줬을 때 */
	private String scrambled() {
		var c = Samples.productIntro();
		var cards = c.cards().stream().map(card -> Map.of("index", card.index() * 10, "role", card.role().name(),
				"photoKind", "SCENE", "slots", card.slots())).toList();
		return mapper.writeValueAsString(Map.of("cards", cards, "caption", c.caption(), "hashtags", c.hashtags()));
	}

	@Test
	void successfulSlotRepairSurvivesAnotherSlotsBadProposal() {
		var base = Samples.productIntro();
		var cards = new ArrayList<>(base.cards());
		var fourth = cards.get(3);
		cards.set(3, new CardCopy(fourth.index(), fourth.role(), fourth.photoKind(), fourth.slots().stream().map(slot ->
				new SlotCopy(slot.name(), slot.text(), slot.factIds(), slot.name().equals("body"))).toList()));
		var fifth = cards.get(4);
		cards.set(4, fifth.withSlotText("body", "가".repeat(90)));
		var raw = base.withCards(cards);
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, copyJson(raw),
				"{\"items\":[{\"card\":4,\"slot\":\"body\",\"text\":\"자체 시험으로 확인한 보온 성능이에요\",\"factIds\":[\"fact_01\"]},{\"card\":5,\"slot\":\"body\",\"text\":\"흡수율 2배\",\"factIds\":[\"missing\"]},{\"card\":1,\"slot\":\"title\",\"text\":\"바꾸면 안 됨\"}]}",
				"{\"items\":[{\"card\":5,\"slot\":\"body\",\"text\":\"매일 챙겨도 짐이 덜해요\",\"factIds\":[\"fact_02\"]}]}")
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(base.template()), Samples.ctx(), stage -> {});
		assertThat(result.copy().cards().get(3).text("body")).isEqualTo("자체 시험으로 확인한 보온 성능이에요");
		assertThat(result.copy().cards().get(3).slot("body").generalKnowledge()).isFalse();
		assertThat(result.copy().cards().get(4).slot("body").factIds()).containsExactly("fact_02");
		assertThat(result.copy().cards().getFirst()).isEqualTo(base.cards().getFirst());
		assertThat(result.copyAttempts()).isEqualTo(1);
		var lastFix = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList().get(2).user();
		assertThat(lastFix).contains("card 5 / slot body").doesNotContain("- card 4 / slot body");
	}

	@Test
	void knowledgeFlagCannotBeClearedWithUnprovenFacts() {
		var base = Samples.productIntro();
		var cards = new ArrayList<>(base.cards());
		var card = cards.get(3);
		cards.set(3, new CardCopy(card.index(), card.role(), card.photoKind(), card.slots().stream().map(slot ->
				new SlotCopy(slot.name(), slot.text(), slot.factIds(), slot.name().equals("body"))).toList()));
		var raw = copyJson(base.withCards(cards));
		var badFix = "{\"items\":[{\"card\":4,\"slot\":\"body\",\"text\":\"근거 없는 주장\",\"factIds\":[\"fact_04\"]}]}";
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY,
				raw, badFix, badFix, raw, badFix, badFix, raw, badFix, badFix);
		var result = engine(llm.on(Stage.REVIEW, "{\"issues\":[]}")).run(Samples.brief(base.template()), Samples.ctx(), stage -> {});
		// 근거 없는 일반 지식 문장은 끝까지 남기지 않고 근거 있는 사실 문장으로 바꾼다
		var body = result.copy().cards().get(3).slot("body");
		assertThat(body.generalKnowledge()).isFalse();
		assertThat(body.factIds()).containsExactly("fact_01");
		assertThat(body.text()).isEqualTo("보온 12시간");
		assertThat(llm.count(Stage.REVIEW)).isEqualTo(1);
		assertThat(llm.count(Stage.COPY)).isEqualTo(9);
	}

	@Test
	void missingReviewSourceRepairsCaptionWithoutChangingCards() {
		var base = Samples.productIntro();
		var b = Samples.brief(base.template());
		var evidence = new app.briefly.ad.domain.look.CreativeEvidence(null, new app.briefly.ad.domain.look.CreativeEvidence.Review(Samples.PRODUCT_ID, "사진 속 모양이 좋아요", "https://example.com/review", true), null);
		var choice = new app.briefly.ad.domain.look.CreativeChoice("choice-v1", app.briefly.ad.domain.look.CreativeChoice.Direction.REVIEW, java.util.Set.of(app.briefly.ad.domain.look.CreativeChoice.Preference.FLOW), app.briefly.ad.domain.look.CreativeChoice.Layout.PHOTO_FIRST, evidence);
		var brief = Samples.createBrief(b.brandId(),b.productId(),b.goal(),b.template(),b.keyMessage(),b.keyFactId(),b.evidence(),b.target(),b.tone(),b.notes(),new app.briefly.ad.domain.look.Look(null,null,null,null,null,null,null,choice),b.genre(),b.cardCount());
		var ctx = app.briefly.ad.domain.context.CreativeMaterials.apply(Samples.ctx(),choice,null,java.time.LocalDate.of(2026,10,19));
		var llm = new ScriptedLlmClient().on(Stage.PLAN,"{}").on(Stage.COPY,good,
				"{\"items\":[{\"card\":1,\"slot\":\"title\",\"text\":\"바꾸면 안 됨\"}],\"caption\":\"사진 속 모양이 좋아요 / https://example.com/review\"}")
				.on(Stage.REVIEW,"{\"issues\":[]}");
		var result=engine(llm).run(brief,ctx,stage -> {});
		assertThat(result.copy().cards()).isEqualTo(base.cards());
		assertThat(result.copy().caption()).contains("사진 속 모양이 좋아요", "https://example.com/review");
		assertThat(result.copyAttempts()).isEqualTo(1);
	}

	@Test
	void complianceRepairsKeepSuccessfulSlotsAcrossRounds() {
		String issue4="{\"card\":4,\"slot\":\"body\",\"rule\":\"과장\",\"reason\":\"사실만 쓰기\"}";
		String issue5="{\"card\":5,\"slot\":\"body\",\"rule\":\"과장\",\"reason\":\"사실만 쓰기\"}";
		var llm=new ScriptedLlmClient().on(Stage.PLAN,"{}").on(Stage.COPY,good,
				"{\"items\":[{\"card\":4,\"slot\":\"body\",\"text\":\"자체 시험으로 확인한 보온 성능이에요\",\"factIds\":[\"fact_01\"]},{\"card\":5,\"slot\":\"body\",\"text\":\"모르는 내용\",\"factIds\":[\"missing\"]}]}",
				"{\"items\":[{\"card\":5,\"slot\":\"body\",\"text\":\"매일 챙겨도 짐이 덜해요\",\"factIds\":[\"fact_02\"]}]}")
				.on(Stage.REVIEW,"{\"issues\":["+issue4+","+issue5+"]}","{\"issues\":["+issue5+"]}","{\"issues\":[]}");
		var result=engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO),Samples.ctx(),stage -> {});
		assertThat(result.copy().cards().get(3).text("body")).isEqualTo("자체 시험으로 확인한 보온 성능이에요");
		assertThat(result.copy().cards().get(4).text("body")).isEqualTo("매일 챙겨도 짐이 덜해요");
		assertThat(llm.count(Stage.COPY)).isEqualTo(3);
		var calls=llm.calls.stream().filter(c -> c.stage()==Stage.COPY).toList();
		assertThat(calls.getLast().user()).contains("- card 5 / slot body").doesNotContain("- card 4 / slot body");
	}

	@Test
	void repetitionIsRepairedWithoutRegeneratingPassedCards() {
		var base=Samples.productIntro();
		var cards=new ArrayList<>(base.cards());
		cards.set(4,cards.get(4).withSlotText("body",cards.get(4).text("title")+" 제품이에요"));
		var llm=new ScriptedLlmClient().on(Stage.PLAN,"{}").on(Stage.COPY,copyJson(base.withCards(cards)),
				"{\"items\":[{\"card\":5,\"slot\":\"body\",\"text\":\"매일 챙겨도 짐이 덜해요\",\"factIds\":[\"fact_02\"]}]}")
				.on(Stage.REVIEW,"{\"issues\":[]}");
		var result=engine(llm).run(Samples.brief(base.template()),Samples.ctx(),stage -> {});
		assertThat(result.copy().cards().getFirst()).isEqualTo(base.cards().getFirst());
		assertThat(result.copy().cards().get(4).text("body")).isEqualTo("매일 챙겨도 짐이 덜해요");
		var calls=llm.calls.stream().filter(c -> c.stage()==Stage.COPY).toList();
		assertThat(calls).hasSize(2);
		assertThat(calls.getLast().user()).contains("## 고칠 칸","제목 반복");
	}

	@Test
	void exhaustedPartialRepairsRetryWholeCopyWithFeedback() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY,
				tooLong, "{\"items\":[]}", "{\"items\":[]}", good)
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
		assertThat(result.copyAttempts()).isEqualTo(2);
		assertThat(result.copy().cards()).isEqualTo(Samples.productIntro().cards());
		var calls = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList();
		assertThat(calls).hasSize(4);
		assertThat(calls.getLast().user()).contains("90자").doesNotContain("## 고칠 칸");
	}

	@Test
	void remainingRepetitionIsPolishedOnceWithoutNotice() {
		var base = Samples.productIntro();
		var cards = new ArrayList<>(base.cards());
		cards.set(4, cards.get(4).withSlotText("body", cards.get(4).text("title") + " 제품이에요"));
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY,
				copyJson(base.withCards(cards)), "{\"items\":[]}")
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var result = engine(llm).run(Samples.brief(base.template()), Samples.ctx(), stage -> {});
		// 품질만 남으면 다시 쓰기(전체 재시도)를 하지 않는다
		assertThat(result.copyAttempts()).isEqualTo(1);
		assertThat(result.copy().cards()).isEqualTo(cards);
		assertThat(llm.count(Stage.COPY)).isEqualTo(2);
		assertThat(llm.count(Stage.REVIEW)).isEqualTo(1);
		// 문장 품질은 한 번만 다듬고, 남아도 안내를 띄우지 않는다
		assertThat(result.notices()).noneMatch(n -> n.kind() == CopyNotice.Kind.STYLE);
		var calls = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).toList();
		assertThat(calls.getLast().user()).contains("## 고칠 칸", "card 5 / slot body").doesNotContain("card 1 / slot title");
	}

	@Test
	void lastAttemptCanRepairOneRepeatedBody() {
		var base = Samples.productIntro();
		var cards = new ArrayList<>(base.cards());
		cards.set(4, cards.get(4).withSlotText("body", cards.get(4).text("title") + " 제품이에요"));
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, copyJson(base.withCards(cards)),
				"{\"items\":[{\"card\":5,\"slot\":\"body\",\"text\":\"매일 챙겨도 짐이 덜해요\",\"factIds\":[\"fact_02\"]}]}")
				.on(Stage.REVIEW, "{\"issues\":[]}");
		var engine = new CopyEngine(new app.briefly.ad.adapter.out.ai.PromptCopyAi(llm, new PromptAssembler(), mapper), 0);
		var result = engine.run(Samples.brief(base.template()), Samples.ctx(), stage -> {});
		assertThat(result.copyAttempts()).isEqualTo(1);
		assertThat(result.copy().cards().get(4).text("body")).isEqualTo("매일 챙겨도 짐이 덜해요");
		assertThat(result.copy().cards().getFirst()).isEqualTo(base.cards().getFirst());
		assertThat(result.notices()).isEmpty();
		assertThat(llm.count(Stage.COPY)).isEqualTo(2);
	}

	private CopyEngine engine(ScriptedLlmClient llm) {
		return new CopyEngine(new app.briefly.ad.adapter.out.ai.PromptCopyAi(llm, new PromptAssembler(), mapper), props.limits().maxRetries());
	}

	private String copyJson(CopyResult c) {
		var cards = c.cards().stream().map(card -> Map.of("index", card.index(), "role", card.role().name(),
				"slots", card.slots())).toList();
		return mapper.writeValueAsString(Map.of("cards", cards, "caption", c.caption(), "hashtags", c.hashtags()));
	}
}
