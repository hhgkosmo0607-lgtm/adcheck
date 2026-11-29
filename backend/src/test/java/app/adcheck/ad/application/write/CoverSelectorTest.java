package app.adcheck.ad.application.write;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import app.adcheck.ad.adapter.out.ai.PromptAssembler;
import app.adcheck.ad.adapter.out.ai.PromptCopyAi;
import app.adcheck.ad.domain.CopyResult;
import app.adcheck.ad.domain.TemplateType;
import app.adcheck.ad.domain.write.CoverCandidate;
import app.adcheck.ad.domain.write.CoverHook;
import app.adcheck.platform.ai.LlmClient;
import app.adcheck.platform.ai.LlmException;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.Samples;
import app.adcheck.support.ScriptedLlmClient;
import tools.jackson.databind.json.JsonMapper;

/** 가짜 AI로 점수 선택·사실과 법규 탈락·원문 유지와 추가 호출 수를 확인한다. */
class CoverSelectorTest {
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final CopyResult original = Samples.productIntro();
    private CoverCandidate candidate(String title, int score) {
        return new CoverCandidate(CoverHook.SCENE, title, "텀블러", List.of("fact_01"), score, score, 10, score);
    }
    private CopyResult select(LlmClient llm, List<CoverCandidate> candidates) {
        return new CoverSelector(new PromptCopyAi(llm, new PromptAssembler(), mapper)).select(
                original, candidates, Samples.brief(original.template()), Samples.ctx(), new UsageLog());
    }
    @Test void highestScoreWinsAndOthersRemainInScoreOrder() {
        var llm = new ScriptedLlmClient().on(Stage.REVIEW, "{\"issues\":[]}");
        var candidates = List.of(candidate("낮은 점수", 3), candidate("높은 점수", 9), candidate("중간 점수", 6),
                candidate("네 번째", 4), candidate("다섯 번째", 2), candidate("여섯 번째", 1), candidate("일곱 번째", 0));
        var copy = select(llm, candidates);
        assertThat(copy.cards().getFirst().text("title")).isEqualTo("높은 점수");
        assertThat(copy.coverOptions()).extracting(o -> o.title()).containsExactly("중간 점수", "네 번째", "낮은 점수", "다섯 번째", "여섯 번째", "일곱 번째");
        assertThat(copy.cards().subList(1, copy.cards().size())).isEqualTo(original.cards().subList(1, original.cards().size()));
        assertThat(copy.caption()).isEqualTo(original.caption());
        assertThat(llm.count(Stage.REVIEW)).isEqualTo(1);
    }
    @Test void badFactLengthForbiddenAndDuplicateCandidatesAreRemovedBeforeReview() {
        var llm = new ScriptedLlmClient().on(Stage.REVIEW, "{\"issues\":[]}");
        var unknown = new CoverCandidate(CoverHook.NUMBER, "없는 사실", "텀블러", List.of("missing"), 10, 10, 10, 10);
        var unsupported = new CoverCandidate(CoverHook.NUMBER, "근거 없음", "텀블러", List.of(), 10, 10, 10, 10);
        var noEvidence = new CoverCandidate(CoverHook.NUMBER, "근거 없는 등록 사실", "텀블러", List.of("fact_04"), 10, 10, 10, 10);
        var copy = select(llm, List.of(unknown, unsupported, noEvidence, candidate("가".repeat(100), 10), candidate("질병 치료", 10), candidate("좋은 후보", 7), candidate("좋은 후보", 6)));
        assertThat(copy.cards().getFirst().text("title")).isEqualTo("좋은 후보");
        assertThat(copy.coverOptions()).isEmpty();
        assertThat(llm.calls.getFirst().user()).doesNotContain("\"text\":\"없는 사실\"", "\"text\":\"근거 없음\"", "근거 없는 등록 사실", "질병 치료");
    }
    @Test void semanticFactOrLawIssueFallsBackToNextScore() {
        var llm = new ScriptedLlmClient().on(Stage.REVIEW,
                "{\"issues\":[{\"card\":1,\"slot\":\"title\",\"rule\":\"근거 없는 효능\",\"reason\":\"사실에 없음\"}]}");
        var copy = select(llm, List.of(candidate("검수 탈락", 10), candidate("다음 후보", 8), candidate("다른 안", 7)));
        assertThat(copy.cards().getFirst().text("title")).isEqualTo("다음 후보");
        assertThat(copy.coverOptions()).extracting(o -> o.title()).containsExactly("다른 안");
    }
    @Test void allRejectedOrUnlocatedIssueKeepsOriginal() {
        for (int number : List.of(0, 1)) {
            var llm = new ScriptedLlmClient().on(Stage.REVIEW, "{\"issues\":[{\"card\":" + number + ",\"rule\":\"사실\",\"reason\":\"근거 없음\"}]}");
            assertThat(select(llm, List.of(candidate("탈락 후보", 8)))).isSameAs(original);
        }
    }
    @Test void brokenOrUnavailableReviewKeepsOriginal() {
        assertThat(select(new ScriptedLlmClient().on(Stage.REVIEW, "깨진 JSON"), List.of(candidate("후보", 8)))).isSameAs(original);
        assertThat(select(call -> { throw new LlmException(LlmException.Kind.UNAVAILABLE, "시험 실패"); }, List.of(candidate("후보", 8)))).isSameAs(original);
    }
    @Test void emptyOrInvalidScoresDoNotCallAi() {
        var llm = new ScriptedLlmClient();
        assertThat(select(llm, List.of())).isSameAs(original);
        assertThat(select(llm, List.of(candidate("범위 밖", 11)))).isSameAs(original);
        assertThat(llm.calls).isEmpty();
    }
    @Test void engineReceivesScoresWithCopyAndReviewsCandidatesOnce() {
        var candidates = List.of(candidate("첫 후보", 7), candidate("선택할 후보", 9), candidate("셋째 후보", 3), candidate("넷째 후보", 4), candidate("다섯째 후보", 5));
        var response = mapper.writeValueAsString(Map.of("cards", original.cards(), "caption", original.caption(),
                "hashtags", original.hashtags(), "coverCandidates", candidates));
        var llm = new ScriptedLlmClient().on(Stage.PLAN, "{}").on(Stage.COPY, response).on(Stage.REVIEW, "{\"issues\":[]}");
        var result = new CopyEngine(new PromptCopyAi(llm, new PromptAssembler(), mapper), 0)
                .run(Samples.brief(TemplateType.PRODUCT_INTRO), Samples.ctx(), stage -> {});
        assertThat(result.copy().cards().getFirst().text("title")).isEqualTo("선택할 후보");
        assertThat(result.copy().coverOptions()).hasSize(4);
        assertThat(llm.count(Stage.COPY)).isEqualTo(1);
        assertThat(llm.count(Stage.REVIEW)).isEqualTo(2);
        assertThat(result.usages()).hasSize(4);
        var prompt = llm.calls.stream().filter(c -> c.stage() == Stage.COPY).findFirst().orElseThrow();
        assertThat(prompt.user()).contains("타깃 상황 힌트", Samples.ctx().target(), "CONTRAST", "TWIST");
        assertThat(prompt.system()).contains("최소 5개", "stopping", "truth");
    }
    @Test void missingNullOrFractionalScoreIsIgnoredWithoutReview() {
        for (String score : List.of("null", "1.5", "\"9\"")) {
            var response = mapper.writeValueAsString(Map.of("cards", original.cards(), "caption", original.caption(),
                    "hashtags", original.hashtags(), "coverCandidates", List.of(candidate("후보", 9))))
                    .replace("\"stopping\":9", "\"stopping\":" + score);
            var llm = new ScriptedLlmClient().on(Stage.COPY, response);
            var draft = new PromptCopyAi(llm, new PromptAssembler(), mapper).draft(Samples.brief(original.template()), Samples.ctx(), "{}", List.of()).value();
            assertThat(draft.candidates()).isEmpty();
            assertThat(draft.copy().cards()).isEqualTo(original.cards());
        }
    }
    @Test void malformedCandidateDoesNotBreakOriginalCopy() {
        var response = mapper.writeValueAsString(Map.of("cards", original.cards(), "caption", original.caption(), "hashtags", original.hashtags()))
                .replaceFirst("\\{", "{\"coverCandidates\":[{\"hook\":\"UNKNOWN\"},null,42],");
        var llm = new ScriptedLlmClient().on(Stage.COPY, response);
        var draft = new PromptCopyAi(llm, new PromptAssembler(), mapper).draft(Samples.brief(original.template()), Samples.ctx(), "{}", List.of()).value();
        assertThat(draft.copy().cards()).isEqualTo(original.cards());
        assertThat(draft.candidates()).isEmpty();
    }
}
