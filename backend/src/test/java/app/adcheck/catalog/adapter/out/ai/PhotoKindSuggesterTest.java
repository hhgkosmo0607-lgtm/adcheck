package app.adcheck.catalog.adapter.out.ai;

import static org.assertj.core.api.Assertions.*;

import java.awt.Color;
import java.util.Optional;
import java.util.List;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import app.adcheck.shared.domain.PhotoFocus;

import app.adcheck.catalog.application.port.PhotoKindAi;
import app.adcheck.catalog.domain.Asset;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.Samples;
import app.adcheck.support.ScriptedLlmClient;

/** 사진 한 번 호출의 종류·피사체 위치와 예전 한 단어 답을 확인한다. */
class PhotoKindSuggesterTest {
	@Test void sendsOnePhotoOnPhotoKindStageEvenWithV1Prompts() {
		for (var version : new String[] { "v1", "v2" }) {
			var llm = new ScriptedLlmClient().on(Stage.PHOTO_KIND, "{\"kind\":\"SCENE\",\"focus\":{\"x\":0.1,\"y\":0.2,\"w\":0.4,\"h\":0.5}}");
			var judged = new PhotoKindSuggester(llm, new FactPrompts(version), JsonMapper.builder().build()).judge(Samples.photo(Color.WHITE, Color.GRAY), "image/jpeg");
			assertThat(judged.kind()).contains(Asset.Kind.SCENE);
			assertThat(judged.usages()).singleElement().satisfies(u -> assertThat(u.stage()).isEqualTo(Stage.PHOTO_KIND));
			assertThat(judged.focus()).isEqualTo(new PhotoFocus(0.1, 0.2, 0.4, 0.5));
			assertThat(llm.calls).hasSize(1);
			var call = llm.calls.getFirst();
			assertThat(call.images()).hasSize(1);
			assertThat(call.json()).isTrue();
			assertThat(call.system()).contains("PRODUCT", "DETAIL", "SCENE");
		}
	}

	@Test void readsLooseAnswersAndRejectsUnclearOnes() {
		assertThat(PhotoKindSuggester.parse("detail.")).contains(Asset.Kind.DETAIL);
		assertThat(PhotoKindSuggester.parse("**PRODUCT**")).contains(Asset.Kind.PRODUCT);
		assertThat(PhotoKindSuggester.parse(" scene\n")).contains(Asset.Kind.SCENE);
		assertThat(PhotoKindSuggester.parse("PRODUCT 또는 SCENE")).isEmpty();
		assertThat(PhotoKindSuggester.parse("잘 모르겠어요")).isEmpty();
		assertThat(PhotoKindSuggester.parse("LOGO")).isEqualTo(Optional.empty());
		assertThat(PhotoKindSuggester.parse(null)).isEmpty();
	}

	@Test void readsFocusAndKeepsKindWhenFocusIsMissingOrInvalid() {
		var suggester = new PhotoKindSuggester(new ScriptedLlmClient(), new FactPrompts(),
				JsonMapper.builder().build());
		var valid = suggester.parseReply("""
				{"kind":"PRODUCT","focus":{"x":0.31,"y":0.20,"w":0.40,"h":0.55}}
				""", List.of());
		assertThat(valid.kind()).contains(Asset.Kind.PRODUCT);
		assertThat(valid.focus()).isEqualTo(new PhotoFocus(0.31, 0.20, 0.40, 0.55));
		for (String focus : new String[] { "null", "{}", "[]", "false",
				"{\"x\":-0.1,\"y\":0,\"w\":0.4,\"h\":0.5}",
				"{\"x\":0.8,\"y\":0,\"w\":0.4,\"h\":0.5}",
				"{\"x\":0,\"y\":0,\"w\":0,\"h\":0.5}",
				"{\"x\":\"0.1\",\"y\":0,\"w\":0.4,\"h\":0.5}",
				"{\"x\":null,\"y\":0,\"w\":0.4,\"h\":0.5}" }) {
			var result = suggester.parseReply("{\"kind\":\"SCENE\",\"focus\":" + focus + "}", List.of());
			assertThat(result.kind()).contains(Asset.Kind.SCENE);
			assertThat(result.focus()).isNull();
		}
		assertThat(suggester.parseReply("{\"kind\":\"DETAIL\"}", List.of()).focus()).isNull();
		assertThat(suggester.parseReply("{broken", List.of()).kind()).isEmpty();
	}

	@Test void failureKeepsUsageSoFar() {
		var llm = new ScriptedLlmClient(); // 준비된 답 없음 → 호출 실패
		assertThatThrownBy(() -> new PhotoKindSuggester(llm, new FactPrompts(), JsonMapper.builder().build()).judge(new byte[] { 1 }, "image/png"))
				.isInstanceOf(PhotoKindAi.Failed.class);
	}
}
