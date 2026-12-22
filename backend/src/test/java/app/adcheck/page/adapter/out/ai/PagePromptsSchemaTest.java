package app.adcheck.page.adapter.out.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import app.adcheck.page.domain.PageCategory;
import app.adcheck.page.domain.PageDraft;
import app.adcheck.page.domain.PageKind;
import app.adcheck.page.domain.PageOptions;
import app.adcheck.shared.domain.ai.Stage;
import app.adcheck.support.Samples;

/** 글 쓰기·고치기·의미 검수 호출은 답의 모양(JSON 스키마)을 함께 넘긴다. 모양은 지시문의 "출력"과 같다. */
class PagePromptsSchemaTest {
	final PagePrompts prompts = new PagePrompts();

	@Test
	@SuppressWarnings("unchecked")
	void writeRepairAndReviewCallsCarryTheirSchema() {
		var write = prompts.write(PageKind.BLOG, Samples.sheet(), PageOptions.defaults());
		var draft = new PageDraft("제목", List.of());
		var repair = prompts.repair(Samples.sheet(), draft, List.of());
		var review = prompts.review(Samples.sheet(), draft);

		assertThat(write.stage()).isEqualTo(Stage.COPY);
		assertThat(write.json()).isTrue();
		assertThat(write.schema().name()).isEqualTo("page_write");
		var top = (Map<String, Object>) write.schema().schema().get("properties");
		assertThat(top.keySet()).containsExactly("plan", "title", "sections");
		assertThat(write.schema().schema().get("additionalProperties")).isEqualTo(false);
		assertThat((List<String>) write.schema().schema().get("required")).containsExactly("plan", "title", "sections");
		assertThat(write.schema().schema().toString()).contains("sceneQuery");
		assertThat(write.system()).contains("sceneQuery");
		assertThat(write.user()).contains("sunlit forest");
		assertThat(prompts.write(PageKind.DETAIL, Samples.sheet(), PageOptions.defaults()).schema().schema().toString())
				.doesNotContain("sceneQuery");

		assertThat(repair.schema().name()).isEqualTo("page_repair");
		assertThat(((Map<String, Object>) repair.schema().schema().get("properties")).keySet()).containsExactly("blocks");
		assertThat(review.stage()).isEqualTo(Stage.REVIEW);
		assertThat(review.schema().name()).isEqualTo("page_review");
		assertThat(((Map<String, Object>) review.schema().schema().get("properties")).keySet()).containsExactly("findings");
	}

	@Test
	void foodGuideSeparatesServerFilledListsFromServingInstructions() {
		var write = prompts.write(PageKind.DETAIL, Samples.sheet(), PageOptions.defaults().withCategory(PageCategory.FOOD));
		assertThat(write.user()).contains("## 업종\n식품", "HERO, FEATURE, RAW_MATERIALS, NUTRITION, HOWTO, SPECS, PURCHASE");
		assertThat(write.system()).contains("먹는 법·보관", "원재료(RAW_MATERIALS)", "영양정보(NUTRITION)", "건강기능식품");
	}
}
