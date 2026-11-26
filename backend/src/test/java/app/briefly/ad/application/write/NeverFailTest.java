package app.briefly.ad.application.write;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import app.briefly.ad.adapter.out.ai.PromptAssembler;
import app.briefly.ad.adapter.out.ai.PromptCopyAi;
import app.briefly.ad.domain.CardCopy;
import app.briefly.ad.domain.CopyNotice;
import app.briefly.ad.domain.CopyResult;
import app.briefly.ad.domain.SlotCopy;
import app.briefly.ad.domain.TemplateType;
import app.briefly.ad.domain.check.ComplianceRules;
import app.briefly.ad.domain.check.CopyValidator;
import app.briefly.ad.domain.write.EngineFailure;
import app.briefly.ad.domain.write.EngineResult;
import app.briefly.shared.domain.ai.Stage;
import app.briefly.support.Samples;
import app.briefly.support.ScriptedLlmClient;

/**
 * 가짜 AI가 고치기 횟수 끝까지 같은 문제로 답해도 광고가 완성되는지 (문제 종류별). 완성할 수 없는 경우는
 * 내부 검사 문구 대신 쉬운 말로 실패하는지.
 */
class NeverFailTest {

	JsonMapper mapper = JsonMapper.builder().build();
	static final String PASS = "{\"issues\":[]}";

	/** 끝까지 같은 문안으로 답하는 AI로 만든다. 검수 답은 순서대로, 마지막 답은 계속 쓴다 */
	EngineResult run(CopyResult wrong, String... reviews) {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, json(wrong)).on(Stage.REVIEW, reviews.length == 0 ? new String[] { PASS } : reviews);
		return new CopyEngine(new PromptCopyAi(llm, new PromptAssembler(), mapper), 2)
				.run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
	}

	/** 카드 하나의 칸 하나를 바꾼 예시 문안 */
	static CopyResult changed(int card, String slot, UnaryOperator<SlotCopy> change) {
		var base = Samples.productIntro();
		var cards = new ArrayList<>(base.cards());
		var c = cards.get(card - 1);
		cards.set(card - 1, new CardCopy(c.index(), c.role(), c.photoKind(),
				c.slots().stream().map(s -> s.name().equals(slot) ? change.apply(s) : s).toList()));
		return base.withCards(cards);
	}

	String json(CopyResult c) {
		var cards = c.cards().stream().map(card -> Map.of("index", card.index(), "role", card.role().name(), "slots", card.slots())).toList();
		return mapper.writeValueAsString(Map.of("cards", cards, "caption", c.caption() == null ? "" : c.caption(), "hashtags", c.hashtags()));
	}

	/** 완성된 문안은 자동 검사·규칙 검수를 모두 통과한다 */
	static void assertFinished(EngineResult result) {
		var brief = Samples.brief(TemplateType.PRODUCT_INTRO);
		assertThat(CopyValidator.validate(result.copy(), brief, Samples.ctx())).isEmpty();
		assertThat(ComplianceRules.check(result.copy(), Samples.ctx(), brief.genre())).isEmpty();
	}

	@Test
	void missingFactIdIsFilledWithoutChangingSentence() {
		var result = run(changed(5, "body", s -> new SlotCopy(s.name(), s.text(), List.of(), false)));
		assertFinished(result);
		var body = result.copy().cards().get(4).slot("body");
		assertThat(body.factIds()).containsExactly("fact_02");
		assertThat(body.text()).isEqualTo(Samples.productIntro().cards().get(4).text("body"));
		assertThat(result.notices()).isEmpty();
	}

	@Test
	void unknownFactIdIsReplaced() {
		var result = run(changed(5, "body", s -> new SlotCopy(s.name(), s.text(), List.of("fact_99"), false)));
		assertFinished(result);
		assertThat(result.copy().cards().get(4).slot("body").factIds()).containsExactly("fact_02");
	}

	@Test
	void missingKeyMessageIsPutBack() {
		var result = run(changed(4, "body", s -> new SlotCopy(s.name(), s.text(), List.of(), false)));
		assertFinished(result);
		assertThat(result.copy().cards().get(3).slot("body").factIds()).containsExactly("fact_01");
	}

	@Test
	void emptyTitleGetsProductName() {
		var result = run(changed(3, "title", s -> new SlotCopy(s.name(), "", List.of(), false)));
		assertFinished(result);
		assertThat(result.copy().cards().get(2).text("title")).startsWith("온기로 데일리");
		assertThat(result.notices()).anyMatch(n -> n.card() == 3 && "title".equals(n.slot()) && n.kind() == CopyNotice.Kind.FIXED);
	}

	@Test
	void emptyCaptionGetsDefault() {
		var result = run(Samples.productIntro().withCaption(""));
		assertFinished(result);
		assertThat(result.copy().caption()).contains("온기로 데일리 텀블러", "보온 12시간");
	}

	/** 법규 규칙에 걸린 문장만 빼고 나머지는 남긴다. 확인이 필요한 곳으로 표시한다 */
	@Test
	void forbiddenSentenceIsRemovedAndMarkedForCheck() {
		var result = run(changed(6, "body", s -> new SlotCopy(s.name(), "업계 최고의 세척 편의성. 뚜껑까지 식기세척기에 넣어도 괜찮아요",
				s.factIds(), false)));
		assertFinished(result);
		assertThat(result.copy().cards().get(5).text("body")).isEqualTo("뚜껑까지 식기세척기에 넣어도 괜찮아요");
		assertThat(result.notices()).singleElement().satisfies(n -> {
			assertThat(n.kind()).isEqualTo(CopyNotice.Kind.CHECK);
			assertThat(n.card()).isEqualTo(6);
			assertThat(n.message()).contains("확인");
		});
	}

	/** AI 검수가 끝까지 같은 표현을 지적하면 그 표현을 빼고, 마지막 검수는 통과가 아니라 자동 게시하지 않는다 */
	@Test
	void aiReviewIssueIsRemovedAndLeftUnpassed() {
		String issue = "{\"issues\":[{\"card\":7,\"slot\":\"body\",\"text\":\"더 오래 따뜻해요\",\"rule\":\"과장\",\"reason\":\"근거 없는 효과\"}]}";
		var result = run(Samples.productIntro(), issue);
		assertFinished(result);
		assertThat(result.copy().cards().get(6).text("body")).doesNotContain("더 오래 따뜻해요").isNotBlank();
		assertThat(result.reviews().getLast().passed()).isFalse();
		assertThat(result.notices()).anyMatch(n -> n.kind() == CopyNotice.Kind.CHECK && n.card() == 7);
	}

	@Test
	void captionStyleStillCompletesAfterRepairAttempts() {
		var wrong = Samples.productIntro().withCaption("6가지 컬러 구성. 6가지 컬러 구성. 6가지 컬러 구성. 이 글을 공유해봐.");
		var result = run(wrong);
		assertFinished(result);
		assertThat(result.copy().caption()).isEqualTo(wrong.caption());
		assertThat(result.copy().hashtags()).isEqualTo(wrong.hashtags());
		// 문장 품질 안내는 띄우지 않는다
		assertThat(result.notices()).noneMatch(n -> n.kind() == CopyNotice.Kind.STYLE);
		assertThat(result.notices()).noneMatch(n -> n.kind() == CopyNotice.Kind.CHECK);
	}

	@Test
	void wrongCardCountFailsInPlainWords() {
		var base = Samples.productIntro();
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, json(base.withCards(base.cards().subList(0, 3)))).on(Stage.REVIEW, PASS);
		assertThatThrownBy(() -> new CopyEngine(new PromptCopyAi(llm, new PromptAssembler(), mapper), 2)
				.run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {}))
				.isInstanceOf(EngineFailure.class)
				.hasMessage("AI가 카드 구성을 끝까지 맞추지 못했어요. 잠시 뒤 다시 만들어 주세요")
				.satisfies(e -> assertThat(((EngineFailure) e).problems()).extracting("ruleLabel").contains("카드 수"));
	}

	@Test
	void unreadableAnswerFailsInPlainWords() {
		var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, "not json").on(Stage.REVIEW, PASS);
		assertThatThrownBy(() -> new CopyEngine(new PromptCopyAi(llm, new PromptAssembler(), mapper), 2)
				.run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {}))
				.isInstanceOf(EngineFailure.class)
				.hasMessage("AI 답을 읽지 못했어요. 잠시 뒤 다시 만들어 주세요");
	}
}
